package lms;

import com.google.gson.FieldNamingPolicy;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

final class PythonLmsClient implements LmsAlgorithms {
    private static final Gson JSON = new GsonBuilder().serializeNulls()
            .setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES).create();
    private final String executable;
    private final Path script;

    PythonLmsClient(String executable, Path script) {
        this.executable = executable;
        this.script = script.toAbsolutePath();
    }

    @Override
    public ModuleOrder order(Course course) {
        return call("A1", Map.of(
                "module_ids", course.modules().stream().map(CourseModule::moduleId).toList(),
                "prerequisites", dependencies(course)), ModuleOrder.class);
    }

    @Override
    public EnrollmentDecision checkEnrollment(Learner learner, Course course,
                                              List<Enrollment> enrollments, List<Payment> payments) {
        return call("A2", Map.of("user", learner, "course", courseData(course),
                "enrollments", enrollments.stream().map(EnrollmentData::from).toList(),
                "payments", payments), EnrollmentDecision.class);
    }

    @Override
    public Grade grade(TestAssignment assignment, Map<Integer, Set<Integer>> selected) {
        return call("A3", Map.of("questions", assignment.questions(), "options", assignment.options(),
                "selected", selected), Grade.class);
    }

    @Override
    public Progress progress(Enrollment enrollment, Set<Integer> viewedLessons,
                             List<Attempt> attempts, int year) {
        Course course = enrollment.course();
        Map<Integer, CourseModule> modules = new LinkedHashMap<>();
        for (CourseModule module : course.modules()) {
            modules.put(module.moduleId(), module);
        }
        return call("A4", Map.of("course", courseData(course), "order", enrollment.order(),
                "modules", modules, "prerequisites", dependencies(course), "lessons", course.lessons(),
                "assignments", course.assignments().stream().map(AssignmentData::from).toList(),
                "viewed_lessons", viewedLessons, "attempts", attempts,
                "certificate", Map.of("course_id", course.courseId(), "enrollment_id", enrollment.id(),
                        "year", year)), Progress.class);
    }

    @Override
    public CourseReport report(Course course, List<Enrollment> enrollments, int topK) {
        List<TestAssignment> tests = course.assignments().stream()
                .filter(TestAssignment.class::isInstance).map(TestAssignment.class::cast).toList();
        Set<Integer> testIds = new java.util.HashSet<>();
        tests.forEach(test -> testIds.add(test.id()));
        List<Attempt> testAttempts = enrollments.stream().flatMap(item -> item.attempts().stream())
                .filter(attempt -> "graded".equals(attempt.status()) && testIds.contains(attempt.assignmentId()))
                .toList();
        List<Answer> answers = testAttempts.stream().flatMap(attempt ->
                attempt.selectedOptions().stream().map(option -> new Answer(attempt.attemptId(), option)))
                .toList();
        return call("A5", Map.of("enrollments", enrollments.stream().map(EnrollmentData::from).toList(),
                "attempts", testAttempts, "answers", answers, "top_k", topK,
                "questions", tests.stream().flatMap(test -> test.questions().stream()).toList(),
                "options", tests.stream().flatMap(test -> test.options().stream()).toList()), CourseReport.class);
    }

    private static List<List<Integer>> dependencies(Course course) {
        return course.prerequisites().stream()
                .map(item -> List.of(item.moduleId(), item.requiredModuleId())).toList();
    }

    private static CourseData courseData(Course course) {
        return new CourseData(course.courseId(), course.status(), course.capacity(),
                course.price(), course.passScore());
    }

    private <T> T call(String operation, Map<String, ?> arguments, Class<T> outputType) {
        try {
            String body = runProcess(JSON.toJson(new Request(operation, arguments)));
            JsonObject response = JSON.fromJson(body, JsonObject.class);
            if (response == null || !response.has("result") || response.get("result").isJsonNull()) {
                String reason = response != null && response.has("error")
                        ? response.get("error").getAsString() : "ответ без результата";
                throw new IOException(reason);
            }
            return JSON.fromJson(response.get("result"), outputType);
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(operation + ": вызов Python прерван", error);
        } catch (IOException | ExecutionException | JsonParseException | IllegalArgumentException error) {
            throw new IllegalStateException(operation + ": " + error.getMessage(), error);
        }
    }

    private String runProcess(String request) throws IOException, InterruptedException, ExecutionException {
        Process process = new ProcessBuilder(executable, "-B", script.toString()).start();
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var stdout = executor.submit(() -> process.getInputStream().readAllBytes());
            var stderr = executor.submit(() -> process.getErrorStream().readAllBytes());
            var send = executor.submit(() -> {
                try (var input = process.getOutputStream()) {
                    input.write(request.getBytes(StandardCharsets.UTF_8));
                }
                return null;
            });
            try {
                if (!process.waitFor(15, TimeUnit.SECONDS)) {
                    throw new IOException("Python не завершился за 15 секунд");
                }
                if (process.exitValue() != 0) {
                    String message = new String(stderr.get(), StandardCharsets.UTF_8).strip();
                    throw new IOException("код завершения " + process.exitValue() + " " + message);
                }
                send.get();
                return new String(stdout.get(), StandardCharsets.UTF_8);
            } finally {
                if (process.isAlive()) {
                    process.destroyForcibly();
                }
            }
        }
    }

    private record Request(String operation, Map<String, ?> arguments) {}
    private record Answer(int attemptId, int optionId) {}
    private record AssignmentData(int assignmentId, int moduleId, int maxScore,
                                  int passScore, int maxAttempts) {
        static AssignmentData from(Assignment assignment) {
            return new AssignmentData(assignment.id(), assignment.moduleId(), assignment.maxScore(),
                    assignment.passScore(), assignment.maxAttempts());
        }
    }
    private record CourseData(int courseId, String status, Integer capacity, int price, int passScore) {}
    private record EnrollmentData(int userId, int courseId, String status, Double finalScore) {
        static EnrollmentData from(Enrollment enrollment) {
            return new EnrollmentData(enrollment.userId(), enrollment.course().courseId(),
                    enrollment.status(), enrollment.finalScore());
        }
    }
}
