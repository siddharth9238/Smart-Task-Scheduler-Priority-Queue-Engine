package com.siddharth.taskscheduler.service;

import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.siddharth.taskscheduler.dto.TaskMetricsResponse;
import com.siddharth.taskscheduler.dto.TaskRequest;
import com.siddharth.taskscheduler.dto.TaskResponse;
import com.siddharth.taskscheduler.model.Task;
import com.siddharth.taskscheduler.model.TaskDependency;
import com.siddharth.taskscheduler.model.TaskStatus;
import com.siddharth.taskscheduler.repository.TaskDependencyRepository;
import com.siddharth.taskscheduler.repository.TaskRepository;

import jakarta.persistence.EntityNotFoundException;

@Service
public class TaskSchedulerService {

    private final TaskRepository taskRepository;
    private final TaskDependencyRepository taskDependencyRepository;
    private final MinHeapPriorityQueue readyQueue;
    private final DependencyGraphService dependencyGraphService;
    private final RetryService retryService;

    public TaskSchedulerService(
            TaskRepository taskRepository,
            TaskDependencyRepository taskDependencyRepository,
            MinHeapPriorityQueue readyQueue,
            DependencyGraphService dependencyGraphService,
            RetryService retryService
    ) {
        this.taskRepository = taskRepository;
        this.taskDependencyRepository = taskDependencyRepository;
        this.readyQueue = readyQueue;
        this.dependencyGraphService = dependencyGraphService;
        this.retryService = retryService;
    }

    @Transactional
    public Task submit(TaskRequest request) {
        List<Long> dependencyIds = normalizeDependencies(request.dependencyIds());
        dependencyGraphService.validateDependenciesExist(dependencyIds);

        Task task = taskRepository.save(new Task(request.priority(), request.deadline(), request.payload()));
        if (dependencyIds.contains(task.getId())) {
            throw new IllegalArgumentException("Task cannot depend on itself");
        }

        dependencyGraphService.assertWouldNotCreateCycle(task.getId(), dependencyIds);
        List<TaskDependency> dependencies = dependencyIds.stream()
                .map(dependencyId -> new TaskDependency(task.getId(), dependencyId))
                .toList();
        taskDependencyRepository.saveAll(dependencies);

        if (dependencyGraphService.areDependenciesCompleted(task.getId())) {
            markReady(task, Instant.now());
        }

        return taskRepository.save(task);
    }

    @Transactional(readOnly = true)
    public Task getById(Long id) {
        return requireTask(id);
    }

    @Transactional(readOnly = true)
    public TaskResponse getByIdWithDependencies(Long id) {
        Task task = requireTask(id);
        List<Long> dependencies = taskDependencyRepository.findByTaskId(id)
                .stream()
                .map(TaskDependency::getDependsOnTaskId)
                .toList();
        return TaskResponse.from(task, dependencies);
    }

    @Transactional(readOnly = true)
    public List<Task> listTasks(TaskStatus status) {
        if (status == null) {
            return taskRepository.findAll();
        }
        return taskRepository.findAll()
                .stream()
                .filter(task -> task.getStatus() == status)
                .toList();
    }

    @Transactional(readOnly = true)
    public TaskMetricsResponse getMetrics() {
        List<Task> tasks = taskRepository.findAll();
        long totalTasks = tasks.size();
        long pendingTasks = tasks.stream().filter(task -> task.getStatus() == TaskStatus.PENDING).count();
        long readyTasks = tasks.stream().filter(task -> task.getStatus() == TaskStatus.READY).count();
        long runningTasks = tasks.stream().filter(task -> task.getStatus() == TaskStatus.RUNNING).count();
        long failedTasks = tasks.stream().filter(task -> task.getStatus() == TaskStatus.FAILED).count();
        long retryingTasks = tasks.stream().filter(task -> task.getStatus() == TaskStatus.RETRYING).count();
        long completedTasks = tasks.stream().filter(task -> task.getStatus() == TaskStatus.COMPLETED).count();
        long overdueReadyTasks = tasks.stream()
                .filter(task -> task.getStatus() == TaskStatus.READY && task.getAvailableAt() != null)
                .filter(task -> task.getAvailableAt().isBefore(Instant.now()))
                .count();

        return new TaskMetricsResponse(
                totalTasks,
                pendingTasks,
                readyTasks,
                runningTasks,
                failedTasks,
                retryingTasks,
                completedTasks,
                readyQueue.size(),
                overdueReadyTasks
        );
    }

    @Transactional(readOnly = true)
    public List<Long> listDependentTaskIds(Long taskId) {
        return taskDependencyRepository.findByDependsOnTaskId(taskId)
                .stream()
                .map(TaskDependency::getTaskId)
                .toList();
    }

    @Transactional
    public void delete(Long id) {
        Task task = requireTask(id);
        if (taskDependencyRepository.existsByDependsOnTaskId(id)) {
            throw new IllegalStateException("Cannot delete task " + id + " because other tasks depend on it");
        }

        readyQueue.removeByTaskId(id);
        taskDependencyRepository.deleteByTaskId(id);
        taskRepository.delete(task);
    }

    @Transactional
    public Optional<Task> markRunning(Long taskId) {
        Optional<Task> maybeTask = taskRepository.findById(taskId);
        if (maybeTask.isEmpty()) {
            return Optional.empty();
        }

        Task task = maybeTask.get();
        if (task.getStatus() != TaskStatus.READY && task.getStatus() != TaskStatus.RETRYING) {
            return Optional.empty();
        }

        Instant now = Instant.now();
        if (task.getAvailableAt() != null && task.getAvailableAt().isAfter(now)) {
            readyQueue.insert(task);
            return Optional.empty();
        }

        task.setStatus(TaskStatus.RUNNING);
        task.setAvailableAt(now);
        return Optional.of(taskRepository.save(task));
    }

    @Transactional
    public void onTaskCompleted(Long taskId) {
        Task task = requireTask(taskId);
        task.setStatus(TaskStatus.COMPLETED);
        task.setAvailableAt(Instant.now());
        taskRepository.save(task);

        enqueueReadyDependents(taskId);
    }

    @Transactional
    public void onTaskFailed(Long taskId, Throwable failure) {
        Task task = requireTask(taskId);
        Instant now = Instant.now();
        task.setStatus(TaskStatus.FAILED);
        task.setAvailableAt(now);

        if (retryService.canRetry(task)) {
            retryService.markForRetry(task, now);
            Task retryingTask = taskRepository.save(task);
            readyQueue.insert(retryingTask);
            return;
        }

        taskRepository.save(task);
    }

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void recoverQueueOnStartup() {
        List<Task> recoverableTasks = taskRepository.findByStatusIn(List.of(
                TaskStatus.PENDING,
                TaskStatus.READY,
                TaskStatus.RETRYING
        ));

        readyQueue.clear();
        for (Task task : recoverableTasks) {
            if (task.getStatus() == TaskStatus.PENDING) {
                if (dependencyGraphService.areDependenciesCompleted(task.getId())) {
                    markReady(task, Instant.now());
                    taskRepository.save(task);
                }
                continue;
            }

            readyQueue.insert(task);
        }
    }

    private void enqueueReadyDependents(Long completedTaskId) {
        Set<Long> dependentTaskIds = taskDependencyRepository.findByDependsOnTaskId(completedTaskId)
                .stream()
                .map(TaskDependency::getTaskId)
                .collect(Collectors.toCollection(LinkedHashSet::new));

        for (Long dependentTaskId : dependentTaskIds) {
            taskRepository.findById(dependentTaskId)
                    .filter(task -> task.getStatus() == TaskStatus.PENDING)
                    .filter(task -> dependencyGraphService.areDependenciesCompleted(task.getId()))
                    .ifPresent(task -> {
                        markReady(task, Instant.now());
                        taskRepository.save(task);
                    });
        }
    }

    private void markReady(Task task, Instant now) {
        task.setStatus(TaskStatus.READY);
        task.setAvailableAt(now);
        readyQueue.insert(task);
    }

    private Task requireTask(Long id) {
        return taskRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Task " + id + " was not found"));
    }

    public List<Long> getTaskDependencyIds(Long taskId) {
        return taskDependencyRepository.findByTaskId(taskId)
                .stream()
                .map(TaskDependency::getDependsOnTaskId)
                .toList();
    }

    private List<Long> normalizeDependencies(Collection<Long> dependencies) {
        if (dependencies.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("Dependency task ids cannot be null");
        }

        return dependencies.stream()
                .distinct()
                .toList();
    }
}
