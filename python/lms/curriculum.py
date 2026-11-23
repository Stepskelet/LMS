"""Алгоритм А1: проверка зависимостей модулей и порядок их прохождения."""
from collections import deque


def build_module_order(module_ids, prerequisites):
    """Возвращает (порядок, остаток) топологической сортировкой Кана.

    prerequisites - список пар (module_id, required_module_id).
    Непустой остаток означает цикл зависимостей или ссылку на чужой модуль.
    """
    known = set(module_ids)
    in_degree = {module_id: 0 for module_id in module_ids}
    followers = {module_id: [] for module_id in module_ids}
    broken = set()

    for module_id, required_id in prerequisites:
        if module_id not in known or required_id not in known:
            broken.update(item for item in (module_id, required_id) if item in known)
            continue
        followers[required_id].append(module_id)
        in_degree[module_id] += 1

    queue = deque(module_id for module_id in module_ids if in_degree[module_id] == 0)
    order = []
    while queue:
        current = queue.popleft()
        order.append(current)
        for follower in followers[current]:
            in_degree[follower] -= 1
            if in_degree[follower] == 0:
                queue.append(follower)

    remainder = [module_id for module_id in module_ids if in_degree[module_id] > 0]
    if broken:
        remainder.extend(item for item in module_ids
                         if item in broken and item not in remainder)
    return order, remainder
