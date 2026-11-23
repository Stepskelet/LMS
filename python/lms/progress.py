"""Алгоритм А4: расчёт прогресса, итоговой оценки и решения о завершении курса."""


def _summarize_attempts(attempts):
    """Собирает лучший балл, число попыток и наличие непроверенных работ."""
    best = {}
    used = {}
    pending = set()
    for attempt in attempts:
        assignment_id = attempt["assignment_id"]
        used[assignment_id] = used.get(assignment_id, 0) + 1
        if attempt["status"] == "pending":
            pending.add(assignment_id)
        elif attempt["score"] > best.get(assignment_id, -1):
            best[assignment_id] = attempt["score"]
    return best, used, pending


def evaluate_progress(course, order, modules, prerequisites, lessons,
                      assignments, viewed_lessons, attempts):
    """Определяет состояние обучения одного слушателя на одном курсе.

    order - порядок модулей, найденный алгоритмом А1; modules - словарь
    module_id: запись модуля; viewed_lessons - множество просмотренных уроков.
    """
    best, used, pending = _summarize_attempts(attempts)

    lessons_by_module = {module_id: [] for module_id in order}
    for lesson in lessons:
        lessons_by_module[lesson["module_id"]].append(lesson["lesson_id"])
    assignments_by_module = {module_id: [] for module_id in order}
    for assignment in assignments:
        assignments_by_module[assignment["module_id"]].append(assignment)
    required_by_module = {module_id: [] for module_id in order}
    for module_id, required_id in prerequisites:
        required_by_module[module_id].append(required_id)

    passed = set()
    available = []
    exhausted = False
    weighted_sum = 0.0
    weight_total = 0.0
    required_total = 0
    required_passed = 0

    for module_id in order:
        module = modules[module_id]
        earned = 0
        maximum = 0
        lessons_viewed = all(lesson_id in viewed_lessons
                             for lesson_id in lessons_by_module[module_id])
        assignments_passed = True
        retake_possible = False
        hopeless = False
        for assignment in assignments_by_module[module_id]:
            assignment_id = assignment["assignment_id"]
            maximum += assignment["max_score"]
            earned += best.get(assignment_id, 0)
            if best.get(assignment_id, -1) >= assignment["pass_score"]:
                continue
            assignments_passed = False
            if assignment_id in pending:
                continue
            if used.get(assignment_id, 0) < assignment["max_attempts"]:
                retake_possible = True
            else:
                hopeless = True

        unlocked = all(required_id in passed
                       for required_id in required_by_module[module_id])
        if unlocked:
            if lessons_viewed and assignments_passed:
                passed.add(module_id)
            elif hopeless:
                exhausted = exhausted or module["is_required"]
            elif retake_possible or not lessons_viewed:
                available.append(module_id)

        if module["is_required"]:
            required_total += 1
            required_passed += module_id in passed
            ratio = earned / maximum if maximum else 1.0
            weighted_sum += module["weight"] * ratio
            weight_total += module["weight"]

    final_score = 0.0
    if weight_total:
        final_score = round(100 * weighted_sum / weight_total, 2)
    percent = 100.0
    if required_total:
        percent = round(100 * required_passed / required_total, 2)

    all_required_passed = required_passed == required_total
    if all_required_passed and final_score >= course["pass_score"]:
        status = "completed"
    elif exhausted or (all_required_passed and not pending):
        status = "failed"
    elif pending and not available:
        status = "awaiting_review"
    else:
        status = "in_progress"

    return {"status": status, "final_score": final_score, "progress": percent,
            "passed": sorted(passed), "available": available}


def make_certificate_number(course_id, enrollment_id, year):
    """Формирует уникальный номер сертификата из ключей зачисления."""
    return f"LMS-{year}-{course_id:04d}-{enrollment_id:06d}"
