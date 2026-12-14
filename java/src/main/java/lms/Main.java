package lms;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class Main {
    private static final Learner FIRST = new Learner(1, "active");
    private static final Learner SECOND = new Learner(2, "active");
    static final Map<Integer, Set<Integer>> FULL = Map.of(401, Set.of(501), 402, Set.of(503, 504));
    static final Map<Integer, Set<Integer>> PARTIAL = Map.of(401, Set.of(501), 402, Set.of(503));

    private Main() {}

    public static void main(String[] args) {
        if (args.length != 1) {
            System.err.println("Укажите путь к python/lms_bridge.py");
            System.exit(2);
        }
        try {
            String python = System.getenv().getOrDefault("LMS_PYTHON", "python3");
            runDemo(new PythonLmsClient(python, Path.of(args[0])));
        } catch (IllegalArgumentException | IllegalStateException error) {
            System.err.println(error.getMessage());
            System.exit(1);
        }
    }

    private static void runDemo(LmsAlgorithms algorithms) {
        LearningService service = new LearningService(algorithms, 2026);
        Course course = course(List.of(new Dependency(102, 101), new Dependency(103, 102)));
        showRejection(() -> service.enroll(1, FIRST, course, List.of()));
        Course cyclic = course(List.of(new Dependency(102, 101), new Dependency(101, 102)));
        showRejection(() -> service.enroll(1, FIRST, cyclic, List.of(payment(FIRST))));

        Enrollment first = service.enroll(1, FIRST, course, List.of(payment(FIRST)));
        System.out.println("А1. Порядок модулей: " + first.order());
        System.out.println("А2. Зачисление: " + first.id());
        service.viewLesson(1, 201);
        Grade best = service.submitTest(1, 301, FULL);
        Grade last = service.submitTest(1, 301, PARTIAL);
        System.out.printf("А3. Попытки: %d/%d и затем %d/%d%n",
                best.score(), best.maxScore(), last.score(), last.maxScore());
        service.viewLesson(1, 202);
        int checked = service.submitManual(1, 302);
        System.out.println("А4. До проверки: " + service.enrollment(1).status());
        Enrollment finished = service.gradeManual(1, checked, 8);
        printOutcome(finished);
        System.out.println("А4. При повторном расчёте: " + service.refresh(1).certificate().number());

        service.enroll(2, SECOND, course, List.of(payment(SECOND)));
        service.viewLesson(2, 201);
        service.submitTest(2, 301, PARTIAL);
        service.viewLesson(2, 202);
        printOutcome(service.gradeManual(2, service.submitManual(2, 302), 8));

        CourseReport report = service.report(course, 2);
        System.out.printf(Locale.ROOT, "А5. Завершили %d из %d, доля %.0f%%, средний балл %.2f%n",
                report.completed(), report.enrolled(), report.completionRate() * 100,
                report.averageScore());
        System.out.println("А5. Вопросы и доли ошибок: " + report.problemQuestions());
    }

    private static void showRejection(Runnable action) {
        try {
            action.run();
            throw new IllegalStateException("Сценарий должен был завершиться отказом");
        } catch (IllegalArgumentException error) {
            System.out.println("Отказ: " + error.getMessage());
        }
    }

    private static void printOutcome(Enrollment enrollment) {
        String number = enrollment.certificate() == null ? "нет" : enrollment.certificate().number();
        System.out.printf(Locale.ROOT, "А4. Зачисление %d: %s, балл %.2f, сертификат %s%n",
                enrollment.id(), enrollment.status(), enrollment.finalScore(), number);
    }

    static Payment payment(Learner learner) {
        return new Payment(learner.userId(), 10, "paid", 5000);
    }

    static Course course(List<Dependency> prerequisites) {
        return new Course(10, "published", 2, 5000, 80,
                List.of(new CourseModule(101, true, 1), new CourseModule(102, true, 2),
                        new CourseModule(103, false, 1)), prerequisites,
                List.of(new Lesson(201, 101), new Lesson(202, 102)),
                List.of(new TestAssignment(301, 101, 2, 1, 3,
                                List.of(new Question(401, 301, 1), new Question(402, 301, 1)),
                                List.of(new Option(501, 401, true), new Option(502, 401, false),
                                        new Option(503, 402, true), new Option(504, 402, true),
                                        new Option(505, 402, false))),
                        new ManualAssignment(302, 102, 10, 7, 1)));
    }
}
