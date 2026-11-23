"""Демонстрация алгоритмов на условном курсе."""
from lms.analytics import build_course_report
from lms.curriculum import build_module_order
from lms.enrollment import check_enrollment
from lms.grading import grade_attempt
from lms.progress import evaluate_progress, make_certificate_number

USER = {"user_id": 1, "status": "active"}
COURSE = {"course_id": 10, "status": "published", "capacity": 2,
          "price": 5000, "pass_score": 70}
MODULES = {
    101: {"is_required": True, "weight": 1},
    102: {"is_required": True, "weight": 2},
    103: {"is_required": False, "weight": 1},
}
PREREQUISITES = [(102, 101), (103, 102)]
LESSONS = [{"lesson_id": 201, "module_id": 101}, {"lesson_id": 202, "module_id": 102}]
ASSIGNMENTS = [
    {"assignment_id": 301, "module_id": 101, "max_score": 2, "pass_score": 1,
     "max_attempts": 3},
    {"assignment_id": 302, "module_id": 102, "max_score": 10, "pass_score": 7,
     "max_attempts": 1},
]
QUESTIONS = [
    {"question_id": 401, "assignment_id": 301, "points": 1},
    {"question_id": 402, "assignment_id": 301, "points": 1},
]
OPTIONS = [
    {"option_id": 501, "question_id": 401, "is_correct": True},
    {"option_id": 502, "question_id": 401, "is_correct": False},
    {"option_id": 503, "question_id": 402, "is_correct": True},
    {"option_id": 504, "question_id": 402, "is_correct": True},
    {"option_id": 505, "question_id": 402, "is_correct": False},
]


def main():
    order, remainder = build_module_order(list(MODULES), PREREQUISITES)
    print("А1. Порядок модулей:", order, "| ошибки структуры:", remainder)

    payments = [{"user_id": 1, "course_id": 10, "status": "paid", "amount": 5000}]
    print("А2. Зачисление:", check_enrollment(USER, COURSE, [], payments))
    print("А2. Без оплаты:", check_enrollment(USER, COURSE, [], []))

    result = grade_attempt(QUESTIONS, OPTIONS, {401: {501}, 402: {503}})
    print("А3. Первая попытка:", result)
    retake = grade_attempt(QUESTIONS, OPTIONS, {401: {501}, 402: {503, 504}})
    print("А3. Вторая попытка:", retake)

    attempts = [
        {"assignment_id": 301, "status": "graded", "score": result["score"]},
        {"assignment_id": 301, "status": "graded", "score": retake["score"]},
    ]
    state = evaluate_progress(COURSE, order, MODULES, PREREQUISITES, LESSONS,
                              ASSIGNMENTS, {201}, attempts)
    print("А4. Промежуточное состояние:", state)

    attempts.append({"assignment_id": 302, "status": "graded", "score": 8})
    state = evaluate_progress(COURSE, order, MODULES, PREREQUISITES, LESSONS,
                              ASSIGNMENTS, {201, 202}, attempts)
    print("А4. Итоговое состояние:", state)
    if state["status"] == "completed":
        print("А4. Сертификат:", make_certificate_number(10, 1, 2026))

    report = build_course_report(
        [{"status": "completed", "final_score": state["final_score"]},
         {"status": "active", "final_score": None}],
        [{"attempt_id": 1, "assignment_id": 301},
         {"attempt_id": 2, "assignment_id": 301}],
        QUESTIONS, OPTIONS,
        [{"attempt_id": 1, "option_id": 501},
         {"attempt_id": 1, "option_id": 503},
         {"attempt_id": 2, "option_id": 501},
         {"attempt_id": 2, "option_id": 503},
         {"attempt_id": 2, "option_id": 504}],
        top_k=2)
    print("А5. Отчёт по курсу:", report)


if __name__ == "__main__":
    main()
