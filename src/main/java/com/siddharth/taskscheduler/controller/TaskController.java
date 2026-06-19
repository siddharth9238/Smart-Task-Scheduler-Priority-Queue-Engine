package com.siddharth.taskscheduler.controller;

import com.siddharth.taskscheduler.dto.TaskMetricsResponse;
import com.siddharth.taskscheduler.dto.TaskRequest;
import com.siddharth.taskscheduler.dto.TaskResponse;
import com.siddharth.taskscheduler.model.Task;
import com.siddharth.taskscheduler.model.TaskStatus;
import com.siddharth.taskscheduler.service.TaskSchedulerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;

@Tag(name = "Tasks", description = "Operations for task submission, querying, deletion, and metrics")
@RestController
@RequestMapping("/api/tasks")
public class TaskController {

    private final TaskSchedulerService taskSchedulerService;

    public TaskController(TaskSchedulerService taskSchedulerService) {
        this.taskSchedulerService = taskSchedulerService;
    }

    @PostMapping
    public ResponseEntity<TaskResponse> submit(@Valid @RequestBody TaskRequest request) {
        Task task = taskSchedulerService.submit(request);
        URI location = ServletUriComponentsBuilder
                .fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(task.getId())
                .toUri();

        return ResponseEntity.created(location).body(TaskResponse.from(task));
    }

    @Operation(summary = "List tasks", description = "List all tasks, optionally filtered by status")
    @GetMapping
    public List<TaskResponse> list(@RequestParam(required = false) TaskStatus status) {
        return taskSchedulerService.listTasks(status)
                .stream()
                .map(task -> {
                    List<Long> dependencies = taskSchedulerService.getTaskDependencyIds(task.getId());
                    return TaskResponse.from(task, dependencies);
                })
                .toList();
    }

    @Operation(summary = "Get task details", description = "Get a task by id with dependency metadata")
    @GetMapping("/{id}")
    public TaskResponse getById(@PathVariable Long id) {
        return taskSchedulerService.getByIdWithDependencies(id);
    }

    @Operation(summary = "Get dependent task IDs", description = "List tasks that depend on a given task")
    @GetMapping("/{id}/dependents")
    public List<Long> getDependents(@PathVariable Long id) {
        return taskSchedulerService.listDependentTaskIds(id);
    }

    @Operation(summary = "Get scheduler metrics", description = "Get runtime metrics for scheduled tasks and queue state")
    @GetMapping("/metrics")
    public TaskMetricsResponse metrics() {
        return taskSchedulerService.getMetrics();
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        taskSchedulerService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
