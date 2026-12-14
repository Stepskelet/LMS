package lms;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class LearningService {
    private final LmsAlgorithms algorithms;
    private final int year;
    private final Map<Integer, Enrollment> enrollments = new LinkedHashMap<>();
    private int nextAttemptId = 1;

    LearningService(LmsAlgorithms algorithms, int year) {
        this.algorithms = algorithms;
        this.year = year;
    }

    Enrollment enroll(int id, Learner learner, Course course, List<Payment> payments) {
        if (enrollments.containsKey(id)) {
            throw new IllegalArgumentException("Идентификатор зачисления занят");
        }
        ModuleOrder order = algorithms.order(course);
        if (!order.errors().isEmpty()) {
            throw new IllegalArgumentException("Некорректные зависимости модулей: " + order.errors());
        }
        EnrollmentDecision decision = algorithms.checkEnrollment(
                learner, course, enrollmentsFor(course), payments);
        if (!decision.allowed()) {
            throw new IllegalArgumentException(decision.reason());
        }
        Enrollment candidate = new Enrollment(id, learner.userId(), course, order.order(),
                Set.of(), List.of(), null, null);
        return saveProgress(candidate, candidate.viewedLessons(), candidate.attempts());
    }

    Enrollment enrollment(int id) {
        Enrollment enrollment = enrollments.get(id);
        if (enrollment == null) {
            throw new IllegalArgumentException("Зачисление не найдено");
        }
        return enrollment;
    }

    Enrollment viewLesson(int id, int lessonId) {
        Enrollment entry = enrollment(id);
        if (entry.viewedLessons().contains(lessonId)) {
            return entry;
        }
        Lesson lesson = entry.course().lessons().stream().filter(item -> item.lessonId() == lessonId)
                .findFirst().orElseThrow(() -> new IllegalArgumentException("Урок не найден"));
        requireAccessible(entry, lesson.moduleId());
        Set<Integer> viewed = new HashSet<>(entry.viewedLessons());
        viewed.add(lessonId);
        return saveProgress(entry, viewed, entry.attempts());
    }

    Grade submitTest(int id, int assignmentId, Map<Integer, Set<Integer>> selected) {
        Enrollment entry = enrollment(id);
        if (!(assignment(entry, assignmentId) instanceof TestAssignment test)) {
            throw new IllegalArgumentException("Задание не является тестом");
        }
        requireAttemptSlot(entry, test);
        Map<Integer, Set<Integer>> validAnswers = new HashMap<>();
        for (Question question : test.questions()) {
            validAnswers.put(question.questionId(), new HashSet<>());
        }
        for (Option option : test.options()) {
            Set<Integer> options = validAnswers.get(option.questionId());
            if (options != null) {
                options.add(option.optionId());
            }
        }
        for (var answer : selected.entrySet()) {
            Set<Integer> options = validAnswers.get(answer.getKey());
            if (options == null) {
                throw new IllegalArgumentException("Ответ относится к неизвестному вопросу");
            }
            if (!options.containsAll(answer.getValue())) {
                throw new IllegalArgumentException("Вариант не относится к указанному вопросу");
            }
        }
        Grade grade = algorithms.grade(test, selected);
        List<Integer> options = selected.values().stream().flatMap(Set::stream).sorted().toList();
        appendAttempt(entry, new Attempt(nextAttemptId, assignmentId, "graded", grade.score(), options));
        return grade;
    }

    int submitManual(int id, int assignmentId) {
        Enrollment entry = enrollment(id);
        if (!(assignment(entry, assignmentId) instanceof ManualAssignment manual)) {
            throw new IllegalArgumentException("Задание не проверяется вручную");
        }
        requireAttemptSlot(entry, manual);
        return appendAttempt(entry, new Attempt(nextAttemptId, assignmentId, "pending", null, List.of()));
    }

    Enrollment gradeManual(int id, int attemptId, int score) {
        Enrollment entry = enrollment(id);
        List<Attempt> updated = new ArrayList<>(entry.attempts());
        for (int index = 0; index < updated.size(); index++) {
            Attempt attempt = updated.get(index);
            if (attempt.attemptId() == attemptId && "pending".equals(attempt.status())) {
                Assignment assignment = assignment(entry, attempt.assignmentId());
                if (score < 0 || score > assignment.maxScore()) {
                    throw new IllegalArgumentException("Балл вне допустимого диапазона");
                }
                updated.set(index, new Attempt(attemptId, attempt.assignmentId(), "graded", score, List.of()));
                return saveProgress(entry, entry.viewedLessons(), updated);
            }
        }
        throw new IllegalArgumentException("Попытка на проверке не найдена");
    }

    Enrollment refresh(int id) {
        Enrollment entry = enrollment(id);
        return saveProgress(entry, entry.viewedLessons(), entry.attempts());
    }

    CourseReport report(Course course, int topK) {
        return algorithms.report(course, enrollmentsFor(course), topK);
    }

    private List<Enrollment> enrollmentsFor(Course course) {
        return enrollments.values().stream()
                .filter(entry -> entry.course().courseId() == course.courseId()).toList();
    }

    private static Assignment assignment(Enrollment entry, int assignmentId) {
        return entry.course().assignments().stream().filter(item -> item.id() == assignmentId)
                .findFirst().orElseThrow(() -> new IllegalArgumentException("Задание не найдено"));
    }

    private static void requireAccessible(Enrollment entry, int moduleId) {
        if (!entry.progress().available().contains(moduleId) && !entry.progress().passed().contains(moduleId)) {
            throw new IllegalArgumentException("Модуль ещё недоступен");
        }
    }

    private static void requireAttemptSlot(Enrollment entry, Assignment assignment) {
        requireAccessible(entry, assignment.moduleId());
        long used = entry.attempts().stream().filter(item -> item.assignmentId() == assignment.id()).count();
        if (used >= assignment.maxAttempts()) {
            throw new IllegalArgumentException("Лимит попыток исчерпан");
        }
    }

    private int appendAttempt(Enrollment entry, Attempt attempt) {
        List<Attempt> attempts = new ArrayList<>(entry.attempts());
        attempts.add(attempt);
        saveProgress(entry, entry.viewedLessons(), attempts);
        return nextAttemptId++;
    }

    private Enrollment saveProgress(Enrollment current, Set<Integer> viewed,
                                    List<Attempt> attempts) {
        Progress progress = algorithms.progress(current, viewed, attempts, year);
        Certificate certificate = current.certificate();
        if (certificate == null && "completed".equals(progress.status())) {
            String number = progress.certificateNumber();
            if (number == null || number.isBlank()) {
                throw new IllegalStateException("A4: отсутствует номер сертификата");
            }
            certificate = new Certificate(number);
        }
        Enrollment updated = new Enrollment(
                current.id(), current.userId(), current.course(),
                current.order(), viewed, attempts, progress, certificate);
        enrollments.put(updated.id(), updated);
        return updated;
    }
}
