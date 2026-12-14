"""Модульные тесты алгоритмов А1-А5."""
import os
import sys
import unittest

sys.path.insert(0, os.path.join(os.path.dirname(__file__), ".."))

from lms.analytics import build_course_report
from lms.curriculum import build_module_order
from lms.enrollment import check_enrollment
from lms.grading import grade_attempt
from lms.progress import evaluate_progress, make_certificate_number


class ModuleOrderTest(unittest.TestCase):
    def test_respects_prerequisites(self):
        order, remainder = build_module_order([3, 1, 2], [(3, 2), (2, 1)])
        self.assertEqual(order, [1, 2, 3])
        self.assertEqual(remainder, [])

    def test_independent_modules_keep_input_order(self):
        self.assertEqual(build_module_order([5, 4], []), ([5, 4], []))

    def test_cycle_is_reported(self):
        order, remainder = build_module_order([1, 2, 3], [(2, 1), (1, 2), (3, 2)])
        self.assertEqual(order, [])
        self.assertEqual(sorted(remainder), [1, 2, 3])

    def test_unknown_module_is_reported(self):
        _, remainder = build_module_order([1, 2], [(2, 99)])
        self.assertEqual(remainder, [2])


class EnrollmentTest(unittest.TestCase):
    def setUp(self):
        self.user = {"user_id": 1, "status": "active"}
        self.course = {"course_id": 10, "status": "published",
                       "capacity": 1, "price": 0}

    def test_free_course_allowed(self):
        self.assertTrue(check_enrollment(self.user, self.course, [], [])[0])

    def test_blocked_user_rejected(self):
        user = {"user_id": 1, "status": "blocked"}
        self.assertFalse(check_enrollment(user, self.course, [], [])[0])

    def test_draft_course_rejected(self):
        course = dict(self.course, status="draft")
        self.assertFalse(check_enrollment(self.user, course, [], [])[0])

    def test_duplicate_rejected(self):
        record = {"course_id": 10, "user_id": 1, "status": "active"}
        self.assertEqual(check_enrollment(self.user, self.course, [record], []),
                         (False, "пользователь уже зачислен"))

    def test_cancelled_pair_cannot_be_inserted_twice(self):
        record = {"course_id": 10, "user_id": 1, "status": "cancelled"}
        self.assertEqual(check_enrollment(self.user, self.course, [record], []),
                         (False, "зачисление ранее отменено"))

    def test_same_user_on_another_course(self):
        record = {"course_id": 11, "user_id": 1, "status": "active"}
        self.assertTrue(check_enrollment(self.user, self.course, [record], [])[0])

    def test_capacity_ignores_cancelled(self):
        cancelled = {"course_id": 10, "user_id": 2, "status": "cancelled"}
        active = {"course_id": 10, "user_id": 3, "status": "active"}
        self.assertTrue(check_enrollment(self.user, self.course, [cancelled], [])[0])
        self.assertEqual(check_enrollment(self.user, self.course, [active], [])[1],
                         "нет свободных мест")

    def test_payment_required(self):
        course = dict(self.course, price=100)
        partial = {"user_id": 1, "course_id": 10, "status": "paid", "amount": 40}
        pending = {"user_id": 1, "course_id": 10, "status": "new", "amount": 60}
        full = {"user_id": 1, "course_id": 10, "status": "paid", "amount": 60}
        self.assertFalse(check_enrollment(self.user, course, [], [partial, pending])[0])
        self.assertTrue(check_enrollment(self.user, course, [], [partial, full])[0])


class GradingTest(unittest.TestCase):
    QUESTIONS = [{"question_id": 1, "points": 2}, {"question_id": 2, "points": 3}]
    OPTIONS = [
        {"option_id": 1, "question_id": 1, "is_correct": True},
        {"option_id": 2, "question_id": 1, "is_correct": False},
        {"option_id": 3, "question_id": 2, "is_correct": True},
        {"option_id": 4, "question_id": 2, "is_correct": True},
    ]

    def test_all_correct(self):
        result = grade_attempt(self.QUESTIONS, self.OPTIONS, {1: {1}, 2: {3, 4}})
        self.assertEqual(result, {"score": 5, "max_score": 5, "wrong": []})

    def test_partial_multiple_choice_gets_no_points(self):
        result = grade_attempt(self.QUESTIONS, self.OPTIONS, {1: {1}, 2: {3}})
        self.assertEqual(result["score"], 2)
        self.assertEqual(result["wrong"], [2])

    def test_extra_option_and_skipped_question(self):
        result = grade_attempt(self.QUESTIONS, self.OPTIONS, {1: {1, 2}})
        self.assertEqual(result["score"], 0)
        self.assertEqual(result["wrong"], [1, 2])


class ProgressTest(unittest.TestCase):
    COURSE = {"pass_score": 70}
    MODULES = {1: {"is_required": True, "weight": 1},
               2: {"is_required": True, "weight": 1}}
    PREREQUISITES = [(2, 1)]
    LESSONS = [{"lesson_id": 11, "module_id": 1}]
    ASSIGNMENTS = [
        {"assignment_id": 21, "module_id": 1, "max_score": 10, "pass_score": 7,
         "max_attempts": 2},
        {"assignment_id": 22, "module_id": 2, "max_score": 10, "pass_score": 7,
         "max_attempts": 1},
    ]

    def evaluate(self, viewed, attempts):
        return evaluate_progress(self.COURSE, [1, 2], self.MODULES, self.PREREQUISITES,
                                 self.LESSONS, self.ASSIGNMENTS, viewed, attempts)

    def test_start_opens_only_first_module(self):
        state = self.evaluate(set(), [])
        self.assertEqual(state["available"], [1])
        self.assertEqual(state["status"], "in_progress")
        self.assertEqual(state["progress"], 0.0)

    def test_best_attempt_counts(self):
        attempts = [{"assignment_id": 21, "status": "graded", "score": 3},
                    {"assignment_id": 21, "status": "graded", "score": 9}]
        state = self.evaluate({11}, attempts)
        self.assertEqual(state["passed"], [1])
        self.assertEqual(state["available"], [2])
        self.assertEqual(state["progress"], 50.0)

    def test_completed(self):
        attempts = [{"assignment_id": 21, "status": "graded", "score": 8},
                    {"assignment_id": 22, "status": "graded", "score": 7}]
        state = self.evaluate({11}, attempts)
        self.assertEqual(state["status"], "completed")
        self.assertEqual(state["final_score"], 75.0)

    def test_exhausted_attempts_fail(self):
        attempts = [{"assignment_id": 21, "status": "graded", "score": 1},
                    {"assignment_id": 21, "status": "graded", "score": 2}]
        state = self.evaluate({11}, attempts)
        self.assertEqual(state["status"], "failed")
        self.assertEqual(state["available"], [])

    def test_pending_review_is_not_failure(self):
        attempts = [{"assignment_id": 21, "status": "graded", "score": 2},
                    {"assignment_id": 21, "status": "pending", "score": None}]
        self.assertEqual(self.evaluate({11}, attempts)["status"], "awaiting_review")

    def test_modules_passed_but_low_final_score_fail(self):
        attempts = [{"assignment_id": 21, "status": "graded", "score": 7},
                    {"assignment_id": 22, "status": "graded", "score": 7}]
        course = {"pass_score": 80}
        state = evaluate_progress(course, [1, 2], self.MODULES, self.PREREQUISITES,
                                  self.LESSONS, self.ASSIGNMENTS, {11}, attempts)
        self.assertEqual(state["status"], "failed")

    def test_unviewed_lesson_keeps_module_available(self):
        attempts = [{"assignment_id": 21, "status": "graded", "score": 9}]
        state = self.evaluate(set(), attempts)
        self.assertEqual(state["status"], "in_progress")
        self.assertEqual(state["available"], [1])
        self.assertEqual(state["passed"], [])

    def test_certificate_number(self):
        self.assertEqual(make_certificate_number(10, 7, 2026), "LMS-2026-0010-000007")


class ReportTest(unittest.TestCase):
    QUESTIONS = [{"question_id": 1, "assignment_id": 5},
                 {"question_id": 2, "assignment_id": 5},
                 {"question_id": 3, "assignment_id": 5}]
    OPTIONS = [{"option_id": 1, "question_id": 1, "is_correct": True},
               {"option_id": 2, "question_id": 2, "is_correct": True},
               {"option_id": 3, "question_id": 3, "is_correct": True}]

    def test_report(self):
        enrollments = [{"status": "completed", "final_score": 80.0},
                       {"status": "completed", "final_score": 90.0},
                       {"status": "active", "final_score": None},
                       {"status": "active", "final_score": None}]
        attempts = [{"attempt_id": 1, "assignment_id": 5},
                    {"attempt_id": 2, "assignment_id": 5}]
        answers = [{"attempt_id": 1, "option_id": 1},
                   {"attempt_id": 2, "option_id": 1},
                   {"attempt_id": 1, "option_id": 2}]
        report = build_course_report(enrollments, attempts, self.QUESTIONS,
                                     self.OPTIONS, answers, top_k=2)
        self.assertEqual(report["completion_rate"], 0.5)
        self.assertEqual(report["average_score"], 85.0)
        self.assertEqual(report["problem_questions"], [(3, 1.0), (2, 0.5)])

    def test_empty_course(self):
        report = build_course_report([], [], [], [], [], top_k=3)
        self.assertEqual(report["completion_rate"], 0.0)
        self.assertEqual(report["problem_questions"], [])


if __name__ == "__main__":
    unittest.main()
