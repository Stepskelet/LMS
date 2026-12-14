package lms;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

record Course(int courseId, String status, Integer capacity, int price, int passScore,
              List<CourseModule> modules, List<Dependency> prerequisites,
              List<Lesson> lessons, List<Assignment> assignments) {
    Course {
        modules = List.copyOf(modules);
        prerequisites = List.copyOf(prerequisites);
        lessons = List.copyOf(lessons);
        assignments = List.copyOf(assignments);
        Set<Integer> moduleIds = modules.stream().map(CourseModule::moduleId)
                .collect(Collectors.toSet());
        if (moduleIds.size() != modules.size()) {
            throw new IllegalArgumentException("Идентификаторы модулей должны быть уникальны");
        }
        if (prerequisites.stream().anyMatch(dependency ->
                !moduleIds.contains(dependency.moduleId())
                        && !moduleIds.contains(dependency.requiredModuleId()))) {
            throw new IllegalArgumentException("Зависимость не связана ни с одним модулем курса");
        }
    }
}

record CourseModule(int moduleId, boolean isRequired, int weight) {}
record Dependency(int moduleId, int requiredModuleId) {}
record Lesson(int lessonId, int moduleId) {}
record Learner(int userId, String status) {}
record Payment(int userId, int courseId, String status, int amount) {}
