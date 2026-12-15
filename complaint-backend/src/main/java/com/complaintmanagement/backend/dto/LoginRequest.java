package com.complaintmanagement.backend.dto;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Email and password used to obtain a JWT session.")
public record LoginRequest(
    @Schema(description = "Registered account email.", example = "user@example.test")
    @NotBlank @Email String email,
    @Schema(description = "Account password, up to 72 characters.", maxLength = 72)
    @NotBlank @Size(max=72) String password
) {}
