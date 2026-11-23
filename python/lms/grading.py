"""Алгоритм А3: автоматическая проверка попытки прохождения теста."""


def grade_attempt(questions, options, selected):
    """Возвращает набранные баллы, максимум и список неверных вопросов.

    Вопрос засчитывается, только если выбранные варианты точно совпали
    с множеством правильных. selected - словарь question_id: набор option_id.
    """
    correct = {question["question_id"]: set() for question in questions}
    for option in options:
        if option["is_correct"] and option["question_id"] in correct:
            correct[option["question_id"]].add(option["option_id"])

    score = 0
    max_score = 0
    wrong = []
    for question in questions:
        question_id = question["question_id"]
        max_score += question["points"]
        if set(selected.get(question_id, ())) == correct[question_id]:
            score += question["points"]
        else:
            wrong.append(question_id)
    return {"score": score, "max_score": max_score, "wrong": wrong}
