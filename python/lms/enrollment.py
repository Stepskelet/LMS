"""Алгоритм А2: проверка условий зачисления на курс."""


def check_enrollment(user, course, enrollments, payments):
    """Возвращает (решение, причина) для заявки пользователя на курс."""
    if user["status"] != "active":
        return False, "учётная запись не активна"
    if course["status"] != "published":
        return False, "курс не опубликован"

    occupied = 0
    for enrollment in enrollments:
        if enrollment["course_id"] != course["course_id"]:
            continue
        cancelled = enrollment["status"] == "cancelled"
        if enrollment["user_id"] == user["user_id"]:
            if cancelled:
                return False, "зачисление ранее отменено"
            return False, "пользователь уже зачислен"
        if not cancelled:
            occupied += 1

    capacity = course["capacity"]
    if capacity is not None and occupied >= capacity:
        return False, "нет свободных мест"

    if course["price"] > 0:
        paid = 0
        for payment in payments:
            if (payment["user_id"] == user["user_id"]
                    and payment["course_id"] == course["course_id"]
                    and payment["status"] == "paid"):
                paid += payment["amount"]
        if paid < course["price"]:
            return False, "курс не оплачен"

    return True, "доступ разрешён"
