package com.siddharth.taskscheduler.service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.siddharth.taskscheduler.exception.CyclicDependencyException;
import com.siddharth.taskscheduler.model.Task;
import com.siddharth.taskscheduler.model.TaskDependency;
import com.siddharth.taskscheduler.model.TaskStatus;
import com.siddharth.taskscheduler.repository.TaskDependencyRepository;
import com.siddharth.taskscheduler.repository.TaskRepository;

@Service
public class DependencyGraphService {

    private final TaskRepository taskRepository;
    private final TaskDependencyRepository taskDependencyRepository;

    public DependencyGraphService(TaskRepository taskRepository, TaskDependencyRepository taskDependencyRepository) {
        this.taskRepository = taskRepository;
        this.taskDependencyRepository = taskDependencyRepository;
    }

    public void validateDependenciesExist(Collection<Long> dependencyIds) {
        Set<Long> requestedIds = new LinkedHashSet<>(dependencyIds);
        if (requestedIds.isEmpty()) {
            return;
        }

        Set<Long> existingIds = taskRepository.findAllById(requestedIds)
                .stream()
                .map(Task::getId)
                .collect(Collectors.toSet());
        requestedIds.removeAll(existingIds);
        if (!requestedIds.isEmpty()) {
            throw new IllegalArgumentException("Unknown dependency task ids: " + requestedIds);
        }
    }

    public void assertWouldNotCreateCycle(Long taskId, Collection<Long> dependsOnTaskIds) {
        Set<Long> taskIds = new LinkedHashSet<>();
        taskIds.add(taskId);
        taskIds.addAll(dependsOnTaskIds);

        List<TaskDependency> existingEdges = taskDependencyRepository.findAll();
        for (TaskDependency dependency : existingEdges) {
            taskIds.add(dependency.getTaskId());
            taskIds.add(dependency.getDependsOnTaskId());
        }

        List<TaskDependency> proposedEdges = new ArrayList<>(existingEdges);
        for (Long dependsOnTaskId : dependsOnTaskIds) {
            proposedEdges.add(new TaskDependency(taskId, dependsOnTaskId));
        }

        topologicalSort(taskIds, proposedEdges);
    }

    public boolean areDependenciesCompleted(Long taskId) {
        List<TaskDependency> dependencies = taskDependencyRepository.findByTaskId(taskId);
        if (dependencies.isEmpty()) {
            return true;
        }

        Set<Long> dependencyIds = dependencies.stream()
                .map(TaskDependency::getDependsOnTaskId)
                .collect(Collectors.toSet());
        Map<Long, TaskStatus> statusesById = taskRepository.findAllById(dependencyIds)
                .stream()
                .collect(Collectors.toMap(Task::getId, Task::getStatus));

        return dependencyIds.stream()
                .allMatch(dependencyId -> statusesById.get(dependencyId) == TaskStatus.COMPLETED);
    }

    public List<Long> topologicalSort(Collection<Long> taskIds, Collection<TaskDependency> dependencies) {
        Map<Long, List<Long>> adjacency = new HashMap<>();
        Map<Long, Integer> indegree = new HashMap<>();

        for (Long taskId : taskIds) {
            if (taskId == null) {
                throw new IllegalArgumentException("task id cannot be null");
            }
            adjacency.putIfAbsent(taskId, new ArrayList<>());
            indegree.putIfAbsent(taskId, 0);
        }

        for (TaskDependency dependency : dependencies) {
            Long from = dependency.getDependsOnTaskId();
            Long to = dependency.getTaskId();
            adjacency.putIfAbsent(from, new ArrayList<>());
            adjacency.putIfAbsent(to, new ArrayList<>());
            indegree.putIfAbsent(from, 0);
            indegree.put(to, indegree.getOrDefault(to, 0) + 1);
            adjacency.get(from).add(to);
        }

        PriorityQueue<Long> zeroIndegree = new PriorityQueue<>();
        for (Map.Entry<Long, Integer> entry : indegree.entrySet()) {
            if (entry.getValue() == 0) {
                zeroIndegree.add(entry.getKey());
            }
        }

        List<Long> order = new ArrayList<>();
        while (!zeroIndegree.isEmpty()) {
            Long current = zeroIndegree.poll();
            order.add(current);

            for (Long neighbor : adjacency.getOrDefault(current, List.of())) {
                int nextIndegree = indegree.merge(neighbor, -1, Integer::sum);
                if (nextIndegree == 0) {
                    zeroIndegree.add(neighbor);
                }
            }
        }

        if (order.size() != indegree.size()) {
            Set<Long> unresolved = new HashSet<>(indegree.keySet());
            unresolved.removeAll(order);
            throw new CyclicDependencyException("Dependency graph contains a cycle involving task ids: " + unresolved);
        }

        return order;
    }
}
