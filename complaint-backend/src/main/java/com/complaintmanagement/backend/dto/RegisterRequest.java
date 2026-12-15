package com.complaintmanagement.backend.dto;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Credentials and profile details for creating a regular USER account.")
public record RegisterRequest(
    @Schema(description = "Display name.", example = "Alex Example")
    @NotBlank @Size(max=80) String name,
    @Schema(description = "Email used to sign in.", example = "user@example.test")
    @NotBlank @Email String email,
    @Schema(description = "Password, 8 to 72 characters.", minLength = 8, maxLength = 72)
    @NotBlank @Size(min=8, max=72) String password
) {}
