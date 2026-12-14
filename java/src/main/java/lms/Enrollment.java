package lms;

import java.util.List;
import java.util.Set;

record Enrollment(int id, int userId, Course course, List<Integer> order,
                  Set<Integer> viewedLessons, List<Attempt> attempts, Progress progress,
                  Certificate certificate) {
    Enrollment {
        order = List.copyOf(order);
        viewedLessons = Set.copyOf(viewedLessons);
        attempts = List.copyOf(attempts);
    }

    String status() { return progress == null ? "active" : progress.status(); }
    Double finalScore() { return progress == null ? null : progress.finalScore(); }
}

record Attempt(int attemptId, int assignmentId, String status, Integer score,
               List<Integer> selectedOptions) {
    Attempt {
        selectedOptions = List.copyOf(selectedOptions);
    }
}

record Certificate(String number) {}
record Progress(String status, double finalScore, double progress,
                List<Integer> passed, List<Integer> available, String certificateNumber) {
    Progress {
        passed = List.copyOf(passed);
        available = List.copyOf(available);
    }
}
