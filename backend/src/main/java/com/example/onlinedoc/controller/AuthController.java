package com.example.onlinedoc.controller;

import com.example.onlinedoc.dto.ApiResponse;
import com.example.onlinedoc.dto.LoginRequest;
import com.example.onlinedoc.dto.LoginResponse;
import com.example.onlinedoc.security.JwtService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import jakarta.annotation.PostConstruct;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final JwtService jwtService;
    private final PasswordEncoder passwordEncoder;

    // Simple in-memory user store (in production, use a database)
    private final Map<String, String> users = new ConcurrentHashMap<>();

    @PostConstruct
    public void init() {
        // Default admin user - password: admin123
        users.put("admin", passwordEncoder.encode("admin123"));
        log.info("Default admin user initialized");
    }

    @PostMapping("/login")
    public ApiResponse<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        String username = request.getUsername();
        String storedPassword = users.get(username);

        if (storedPassword == null || !passwordEncoder.matches(request.getPassword(), storedPassword)) {
            return ApiResponse.error(401, "用户名或密码错误");
        }

        String token = jwtService.generateToken(username);
        long expiresIn = jwtService.getExpirationTime();

        LoginResponse response = LoginResponse.builder()
                .token(token)
                .username(username)
                .expiresIn(expiresIn)
                .build();

        log.info("User logged in: {}", username);
        return ApiResponse.success(response);
    }

    @PostMapping("/register")
    public ApiResponse<String> register(@Valid @RequestBody LoginRequest request) {
        String username = request.getUsername();

        if (users.containsKey(username)) {
            return ApiResponse.error(400, "用户名已存在");
        }

        String encodedPassword = passwordEncoder.encode(request.getPassword());
        users.put(username, encodedPassword);

        log.info("User registered: {}", username);
        return ApiResponse.success("注册成功");
    }

    @GetMapping("/me")
    public ApiResponse<Map<String, String>> getCurrentUser(@RequestHeader("Authorization") String authHeader) {
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return ApiResponse.error(401, "未登录");
        }

        String token = authHeader.substring(7);
        String username = jwtService.extractUsername(token);

        return ApiResponse.success(Map.of("username", username));
    }
}
