package com.siddharth.taskscheduler.dto;

import com.siddharth.taskscheduler.model.Task;
import com.siddharth.taskscheduler.model.TaskStatus;

import java.time.Instant;
import java.util.List;

public record TaskResponse(
        Long id,
        int priority,
        Instant deadline,
        TaskStatus status,
        String payload,
        int retryCount,
        Instant availableAt,
        Instant createdAt,
        Instant updatedAt,
        List<Long> dependsOn
) {

    public static TaskResponse from(Task task) {
        return new TaskResponse(
                task.getId(),
                task.getPriority(),
                task.getDeadline(),
                task.getStatus(),
                task.getPayload(),
                task.getRetryCount(),
                task.getAvailableAt(),
                task.getCreatedAt(),
                task.getUpdatedAt(),
                List.of()
        );
    }

    public static TaskResponse from(Task task, List<Long> dependsOn) {
        return new TaskResponse(
                task.getId(),
                task.getPriority(),
                task.getDeadline(),
                task.getStatus(),
                task.getPayload(),
                task.getRetryCount(),
                task.getAvailableAt(),
                task.getCreatedAt(),
                task.getUpdatedAt(),
                List.copyOf(dependsOn)
        );
    }
}
