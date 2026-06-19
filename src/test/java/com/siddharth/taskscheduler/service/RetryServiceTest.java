package com.siddharth.taskscheduler.service;

import com.siddharth.taskscheduler.model.Task;
import com.siddharth.taskscheduler.model.TaskStatus;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class RetryServiceTest {

    @Test
    void calculateDelayUsesExponentialBackoffAndMaxCap() {
        RetryService retryService = new RetryService(Duration.ofSeconds(1), Duration.ofSeconds(10), 3);

        assertThat(retryService.calculateDelay(0)).isEqualTo(Duration.ofSeconds(1));
        assertThat(retryService.calculateDelay(1)).isEqualTo(Duration.ofSeconds(2));
        assertThat(retryService.calculateDelay(2)).isEqualTo(Duration.ofSeconds(4));
        assertThat(retryService.calculateDelay(8)).isEqualTo(Duration.ofSeconds(10));
    }

    @Test
    void markForRetryMovesTaskIntoRetryingStateWithNextAvailableTime() {
        RetryService retryService = new RetryService(Duration.ofSeconds(1), Duration.ofSeconds(10), 3);
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        Task task = new Task(1, now.plusSeconds(60), "{}");
        task.setStatus(TaskStatus.FAILED);
        task.setRetryCount(1);

        retryService.markForRetry(task, now);

        assertThat(task.getStatus()).isEqualTo(TaskStatus.RETRYING);
        assertThat(task.getRetryCount()).isEqualTo(2);
        assertThat(task.getAvailableAt()).isEqualTo(now.plusSeconds(2));
    }

    @Test
    void canRetryHonorsConfiguredAttemptLimit() {
        RetryService retryService = new RetryService(Duration.ofSeconds(1), Duration.ofSeconds(10), 3);
        Task task = new Task(1, Instant.now().plusSeconds(60), "{}");

        task.setRetryCount(2);
        assertThat(retryService.canRetry(task)).isTrue();

        task.setRetryCount(3);
        assertThat(retryService.canRetry(task)).isFalse();
    }
}
