package com.complaintmanagement.backend.controller;

import com.complaintmanagement.backend.dto.*;
import com.complaintmanagement.backend.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthService auth;
    public AuthController(AuthService auth) { this.auth = auth; }
    @PostMapping("/register") public Map<String,Object> register(@Valid @RequestBody RegisterRequest req) { return auth.register(req); }
    @PostMapping("/login") public Map<String,Object> login(@Valid @RequestBody LoginRequest req) { return auth.login(req); }
}
