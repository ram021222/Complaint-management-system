package com.complaintmanagement.backend.controller;

import com.complaintmanagement.backend.dto.*;
import com.complaintmanagement.backend.service.AuthService;
import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Authentication", description = "Register a USER account and obtain JWT tokens.")
public class AuthController {
    private final AuthService auth;
    public AuthController(AuthService auth) { this.auth = auth; }

    @PostMapping("/register")
    @Operation(summary = "Register a user", description = "Creates a USER account and returns its JWT session.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "User registered; response includes token, id, name, email, and role."),
        @ApiResponse(responseCode = "400", description = "Request validation failed."),
        @ApiResponse(responseCode = "409", description = "Email is already registered.")
    })
    public Map<String,Object> register(@Valid @RequestBody RegisterRequest req) { return auth.register(req); }

    @PostMapping("/login")
    @Operation(summary = "Log in", description = "Authenticates the supplied email and password and returns a JWT session.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Login succeeded; response includes token, id, name, email, and role."),
        @ApiResponse(responseCode = "400", description = "Request validation failed."),
        @ApiResponse(responseCode = "401", description = "Email or password is incorrect.")
    })
    public Map<String,Object> login(@Valid @RequestBody LoginRequest req) { return auth.login(req); }
}
