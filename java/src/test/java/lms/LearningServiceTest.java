package lms;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class LearningServiceTest {
    private static final Learner FIRST = new Learner(1, "active");
    private static final Learner SECOND = new Learner(2, "active");
    private static final String PYTHON = System.getenv().getOrDefault("LMS_PYTHON", "python3");
    private static final Path BRIDGE = Path.of("..", "python", "lms_bridge.py");
    private static final Course COURSE = Main.course(
            List.of(new Dependency(102, 101), new Dependency(103, 102)));

    @Test
    void endToEndUsesBestGradedAttemptAndIssuesOneCertificate() {
        LearningService service = new LearningService(new PythonLmsClient(PYTHON, BRIDGE), 2026);
        assertEquals(List.of(101, 102, 103), enroll(service, FIRST, 1).order());
        service.viewLesson(1, 201);
        assertEquals(2, service.submitTest(1, 301, Main.FULL).score());
        assertEquals(1, service.submitTest(1, 301, Main.PARTIAL).score());
        service.viewLesson(1, 202);
        int pending = service.submitManual(1, 302);
        assertEquals("awaiting_review", service.enrollment(1).status());
        assertNull(service.enrollment(1).certificate());

        Enrollment completed = service.gradeManual(1, pending, 8);
        assertEquals("completed", completed.status());
        assertEquals(86.67, completed.finalScore());
        assertEquals("LMS-2026-0010-000001", completed.certificate().number());
        assertSame(completed.certificate(), service.refresh(1).certificate());

        enroll(service, SECOND, 2);
        service.viewLesson(2, 201);
        service.submitTest(2, 301, Main.PARTIAL);
        service.viewLesson(2, 202);
        Enrollment failed = service.gradeManual(2, service.submitManual(2, 302), 8);
        assertEquals("failed", failed.status());
        assertEquals(70.0, failed.finalScore());
        assertNull(failed.certificate());

        CourseReport report = service.report(COURSE, 2);
        assertEquals(1, report.completed());
        assertEquals(2, report.enrolled());
        assertEquals(0.5, report.completionRate());
        assertEquals(86.67, report.averageScore());
        assertEquals(402, report.problemQuestions().getFirst().getFirst().intValue());
        assertEquals(0.6667, report.problemQuestions().getFirst().get(1).doubleValue());
    }

    @Test
    void rejectsMissingPaymentAndCyclicCourse() {
        LearningService service = new LearningService(new PythonLmsClient(PYTHON, BRIDGE), 2026);
        var unpaid = assertThrows(IllegalArgumentException.class,
                () -> service.enroll(1, FIRST, COURSE, List.of()));
        assertEquals("курс не оплачен", unpaid.getMessage());
        Course cyclic = Main.course(List.of(new Dependency(101, 102), new Dependency(102, 101)));
        var invalid = assertThrows(IllegalArgumentException.class,
                () -> service.enroll(1, FIRST, cyclic, List.of(Main.payment(FIRST))));
        assertTrue(invalid.getMessage().contains("Некорректные зависимости"));
        assertThrows(IllegalArgumentException.class, () -> service.enrollment(1));
    }

    @Test
    void failedProgressCallDoesNotCommitAnAttempt(@TempDir Path tempDir) throws Exception {
        Path script = tempDir.resolve("bridge.py");
        Files.writeString(script, """
                import json, runpy, sys
                path, = sys.argv[1:] if len(sys.argv) > 1 else [%s]
                sys.path.insert(0, __import__('os').path.dirname(path))
                from_run = runpy.run_path(path)
                request = json.load(sys.stdin)
                if request['operation'] == 'A4' and request['arguments']['attempts']:
                    print(json.dumps({'error': 'контрольная ошибка'}))
                else:
                    print(json.dumps({'result': from_run['dispatch'](
                        request['operation'], request['arguments'])}))
                """.formatted("'" + BRIDGE.toAbsolutePath().toString()
                        .replace("\\", "\\\\").replace("'", "\\'") + "'"));
        LearningService service = new LearningService(new PythonLmsClient(PYTHON, script), 2026);
        enroll(service, FIRST, 1);
        Enrollment before = service.viewLesson(1, 201);
        var failure = assertThrows(IllegalStateException.class,
                () -> service.submitTest(1, 301, Main.FULL));
        assertTrue(failure.getMessage().contains("A4: контрольная ошибка"));
        assertSame(before, service.enrollment(1));
    }

    @Test
    void rejectedManualGradeLeavesAttemptPending() {
        LearningService service = new LearningService(new PythonLmsClient(PYTHON, BRIDGE), 2026);
        enroll(service, FIRST, 1);
        service.viewLesson(1, 201);
        service.submitTest(1, 301, Main.FULL);
        service.viewLesson(1, 202);
        int attempt = service.submitManual(1, 302);
        Enrollment pending = service.enrollment(1);
        assertThrows(IllegalArgumentException.class, () -> service.gradeManual(1, attempt, 11));
        assertSame(pending, service.enrollment(1));
        assertEquals("completed", service.gradeManual(1, attempt, 10).status());
        assertThrows(IllegalArgumentException.class, () -> service.gradeManual(1, attempt, 8));
    }

    private static Enrollment enroll(LearningService service, Learner learner, int id) {
        return service.enroll(id, learner, COURSE, List.of(Main.payment(learner)));
    }
}
