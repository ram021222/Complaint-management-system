package com.complaintmanagement.backend.dto;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Pattern;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Credentials and profile details for creating a regular USER account.")
public record RegisterRequest(
    @Schema(description = "Display name.", example = "Alex Example")
    @NotBlank @Size(max=80) String name,
    @Schema(description = "Email used to sign in.", example = "user@example.test")
    @NotBlank @Email String email,
    @Schema(description = "At least 8 characters with a letter, number, and special character. Maximum 72 characters.", minLength = 8, maxLength = 72)
    @NotBlank @Size(min=8, max=72)
    @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*[0-9])(?=.*[^A-Za-z0-9\\s]).+$",
        message = "Password must include a letter, number, and special character")
    String password
) {}
