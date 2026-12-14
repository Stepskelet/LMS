package lms;

import java.util.List;
import java.util.Map;
import java.util.Set;

interface LmsAlgorithms {
    ModuleOrder order(Course course);

    EnrollmentDecision checkEnrollment(
            Learner learner, Course course, List<Enrollment> enrollments,
            List<Payment> payments);

    Grade grade(TestAssignment assignment, Map<Integer, Set<Integer>> selected);

    Progress progress(Enrollment enrollment, Set<Integer> viewedLessons,
                      List<Attempt> attempts, int year);

    CourseReport report(Course course, List<Enrollment> enrollments, int topK);
}

record ModuleOrder(List<Integer> order, List<Integer> errors) {}
record EnrollmentDecision(boolean allowed, String reason) {}
record Grade(int score, int maxScore, List<Integer> wrong) {}
record CourseReport(int enrolled, int completed, double completionRate,
                    double averageScore, List<List<Number>> problemQuestions) {}
