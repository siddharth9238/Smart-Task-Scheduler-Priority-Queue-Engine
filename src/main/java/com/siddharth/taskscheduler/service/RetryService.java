package com.siddharth.taskscheduler.service;

import com.siddharth.taskscheduler.model.Task;
import com.siddharth.taskscheduler.model.TaskStatus;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;

@Service
public class RetryService {

    private final Duration baseDelay;
    private final Duration maxDelay;
    private final int maxAttempts;

    @Autowired
    public RetryService(
            @Value("${scheduler.retry.base-delay-ms}") long baseDelayMs,
            @Value("${scheduler.retry.max-delay-ms}") long maxDelayMs,
            @Value("${scheduler.retry.max-attempts}") int maxAttempts
    ) {
        this(Duration.ofMillis(baseDelayMs), Duration.ofMillis(maxDelayMs), maxAttempts);
    }

    public RetryService(Duration baseDelay, Duration maxDelay, int maxAttempts) {
        if (baseDelay.isNegative() || baseDelay.isZero()) {
            throw new IllegalArgumentException("baseDelay must be positive");
        }
        if (maxDelay.compareTo(baseDelay) < 0) {
            throw new IllegalArgumentException("maxDelay must be greater than or equal to baseDelay");
        }
        if (maxAttempts < 0) {
            throw new IllegalArgumentException("maxAttempts cannot be negative");
        }

        this.baseDelay = baseDelay;
        this.maxDelay = maxDelay;
        this.maxAttempts = maxAttempts;
    }

    public Duration calculateDelay(int retryCount) {
        if (retryCount < 0) {
            throw new IllegalArgumentException("retryCount cannot be negative");
        }

        long multiplier = 1L << Math.min(retryCount, 30);
        Duration delay;
        try {
            delay = baseDelay.multipliedBy(multiplier);
        } catch (ArithmeticException ex) {
            delay = maxDelay;
        }

        return delay.compareTo(maxDelay) > 0 ? maxDelay : delay;
    }

    public boolean canRetry(Task task) {
        return task.getRetryCount() < maxAttempts;
    }

    public Instant nextAvailableAt(Task task, Instant now) {
        return now.plus(calculateDelay(task.getRetryCount()));
    }

    public void markForRetry(Task task, Instant now) {
        task.setStatus(TaskStatus.RETRYING);
        task.setAvailableAt(nextAvailableAt(task, now));
        task.setRetryCount(task.getRetryCount() + 1);
    }
}
