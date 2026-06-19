package com.siddharth.taskscheduler.dto;

public record TaskMetricsResponse(
        long totalTasks,
        long pendingTasks,
        long readyTasks,
        long runningTasks,
        long failedTasks,
        long retryingTasks,
        long completedTasks,
        int readyQueueSize,
        long overdueReadyTasks
) {
}
