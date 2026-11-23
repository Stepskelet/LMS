"""Алгоритм А5: отчёт по курсу и поиск проблемных вопросов."""
import heapq


def build_course_report(enrollments, attempts, questions, options, answers, top_k):
    """Считает завершаемость, средний балл и k вопросов с наибольшей долей ошибок.

    attempts - проверенные автоматически попытки,
    answers - записи выбранных вариантов (attempt_id, option_id).
    """
    completed = 0
    score_sum = 0.0
    for enrollment in enrollments:
        if enrollment["status"] == "completed":
            completed += 1
            score_sum += enrollment["final_score"]

    correct = {question["question_id"]: set() for question in questions}
    by_assignment = {}
    for question in questions:
        assignment_id = question["assignment_id"]
        by_assignment.setdefault(assignment_id, []).append(question["question_id"])
    question_of_option = {}
    for option in options:
        question_of_option[option["option_id"]] = option["question_id"]
        if option["is_correct"] and option["question_id"] in correct:
            correct[option["question_id"]].add(option["option_id"])

    selected = {}
    for answer in answers:
        key = (answer["attempt_id"], question_of_option[answer["option_id"]])
        selected.setdefault(key, set()).add(answer["option_id"])

    shown = {}
    errors = {}
    for attempt in attempts:
        for question_id in by_assignment.get(attempt["assignment_id"], ()):
            shown[question_id] = shown.get(question_id, 0) + 1
            key = (attempt["attempt_id"], question_id)
            if selected.get(key, set()) != correct[question_id]:
                errors[question_id] = errors.get(question_id, 0) + 1

    heap = []
    for question_id, count in shown.items():
        item = (errors.get(question_id, 0) / count, -question_id)
        if len(heap) < top_k:
            heapq.heappush(heap, item)
        elif heap and item > heap[0]:
            heapq.heapreplace(heap, item)

    problem_questions = [(-negative_id, round(rate, 4))
                         for rate, negative_id in sorted(heap, reverse=True)]
    total = len(enrollments)
    return {
        "enrolled": total,
        "completed": completed,
        "completion_rate": round(completed / total, 4) if total else 0.0,
        "average_score": round(score_sum / completed, 2) if completed else 0.0,
        "problem_questions": problem_questions,
    }
