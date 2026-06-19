package com.siddharth.taskscheduler.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.util.List;

public record TaskRequest(
        @Min(value = 0, message = "priority must be zero or greater")
        int priority,

        @NotNull(message = "deadline is required")
        Instant deadline,

        String payload,

        List<Long> dependsOn
) {

    public List<Long> dependencyIds() {
        return dependsOn == null ? List.of() : dependsOn;
    }
}
