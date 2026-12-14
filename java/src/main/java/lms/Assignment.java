package lms;

import java.util.List;

abstract sealed class Assignment permits TestAssignment, ManualAssignment {
    private final int id;
    private final int moduleId;
    private final int maxScore;
    private final int passScore;
    private final int maxAttempts;

    Assignment(int id, int moduleId, int maxScore, int passScore, int maxAttempts) {
        if (maxScore < 1 || passScore < 0 || passScore > maxScore || maxAttempts < 1) {
            throw new IllegalArgumentException("Некорректные параметры задания");
        }
        this.id = id;
        this.moduleId = moduleId;
        this.maxScore = maxScore;
        this.passScore = passScore;
        this.maxAttempts = maxAttempts;
    }

    int id() { return id; }
    int moduleId() { return moduleId; }
    int maxScore() { return maxScore; }
    int passScore() { return passScore; }
    int maxAttempts() { return maxAttempts; }
}

final class TestAssignment extends Assignment {
    private final List<Question> questions;
    private final List<Option> options;

    TestAssignment(int id, int moduleId, int maxScore, int passScore, int maxAttempts,
                   List<Question> questions, List<Option> options) {
        super(id, moduleId, maxScore, passScore, maxAttempts);
        this.questions = List.copyOf(questions);
        this.options = List.copyOf(options);
    }

    List<Question> questions() { return questions; }
    List<Option> options() { return options; }
}

final class ManualAssignment extends Assignment {
    ManualAssignment(int id, int moduleId, int maxScore, int passScore, int maxAttempts) {
        super(id, moduleId, maxScore, passScore, maxAttempts);
    }
}

record Question(int questionId, int assignmentId, int points) {}
record Option(int optionId, int questionId, boolean isCorrect) {}
