"""Замер времени работы алгоритмов при удвоении размера входных данных."""
import gc
import random
import time

from lms.analytics import build_course_report
from lms.curriculum import build_module_order
from lms.enrollment import check_enrollment
from lms.grading import grade_attempt
from lms.progress import evaluate_progress

SIZES = [20000, 40000, 80000, 160000]
REPEATS = 7


def measure(function, *args, **kwargs):
    """Возвращает медиану времени выполнения в миллисекундах."""
    samples = []
    gc.collect()
    gc.disable()
    for _ in range(REPEATS):
        started = time.perf_counter()
        function(*args, **kwargs)
        samples.append(time.perf_counter() - started)
    gc.enable()
    return sorted(samples)[REPEATS // 2] * 1000


def bench_order(n):
    modules = list(range(n))
    edges = [(i, i - random.randint(1, min(i, 50))) for i in range(1, n)]
    return measure(build_module_order, modules, edges)


def bench_enrollment(n):
    user = {"user_id": 0, "status": "active"}
    course = {"course_id": 1, "status": "published", "capacity": None, "price": 10}
    enrollments = [{"course_id": 1, "user_id": i + 1, "status": "active"} for i in range(n)]
    payments = [{"user_id": 0, "course_id": 1, "status": "paid", "amount": 10}]
    return measure(check_enrollment, user, course, enrollments, payments)


def bench_grading(n):
    questions = [{"question_id": i, "points": 1} for i in range(n)]
    options = [{"option_id": i * 4 + j, "question_id": i, "is_correct": j == 0}
               for i in range(n) for j in range(4)]
    selected = {i: {i * 4} for i in range(n)}
    return measure(grade_attempt, questions, options, selected)


def bench_progress(n):
    modules = {i: {"is_required": True, "weight": 1} for i in range(n)}
    order = list(range(n))
    edges = [(i, i - 1) for i in range(1, n)]
    lessons = [{"lesson_id": i, "module_id": i} for i in range(n)]
    assignments = [{"assignment_id": i, "module_id": i, "max_score": 10,
                    "pass_score": 5, "max_attempts": 3} for i in range(n)]
    attempts = [{"assignment_id": i, "status": "graded", "score": 8} for i in range(n)]
    return measure(evaluate_progress, {"pass_score": 70}, order, modules, edges,
                   lessons, assignments, set(range(n)), attempts)


def bench_report(n):
    questions = [{"question_id": i, "assignment_id": i // 20} for i in range(n)]
    options = [{"option_id": i, "question_id": i, "is_correct": True} for i in range(n)]
    attempts = [{"attempt_id": i, "assignment_id": i // 20} for i in range(0, n, 20)]
    answers = [{"attempt_id": (i // 20) * 20, "option_id": i}
               for i in range(n) if i % 3]
    enrollments = [{"status": "completed", "final_score": 80.0} for _ in range(n)]
    return measure(build_course_report, enrollments, attempts, questions, options,
                   answers, top_k=10)


def main():
    random.seed(1)
    cases = [("А1 порядок модулей", bench_order), ("А2 зачисление", bench_enrollment),
             ("А3 проверка теста", bench_grading), ("А4 прогресс", bench_progress),
             ("А5 отчёт по курсу", bench_report)]
    print("Алгоритм;" + ";".join(str(size) for size in SIZES))
    for title, bench in cases:
        values = [bench(size) for size in SIZES]
        print(title + ";" + ";".join(f"{value:.2f}" for value in values))


if __name__ == "__main__":
    main()
