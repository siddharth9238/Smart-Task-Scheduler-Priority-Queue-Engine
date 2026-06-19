package com.siddharth.taskscheduler.controller;

import com.siddharth.taskscheduler.dto.AuthRequest;
import com.siddharth.taskscheduler.dto.AuthResponse;
import com.siddharth.taskscheduler.security.JwtService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final JwtService jwtService;
    private final String demoUsername;
    private final String demoPassword;

    public AuthController(
            JwtService jwtService,
            @Value("${security.demo.username}") String demoUsername,
            @Value("${security.demo.password}") String demoPassword
    ) {
        this.jwtService = jwtService;
        this.demoUsername = demoUsername;
        this.demoPassword = demoPassword;
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody AuthRequest request) {
        if (!demoUsername.equals(request.username()) || !demoPassword.equals(request.password())) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        return ResponseEntity.ok(new AuthResponse(jwtService.generateToken(request.username()), "Bearer"));
    }
}
