package com.siddharth.taskscheduler.dto;

public record AuthResponse(
        String token,
        String tokenType
) {
}
