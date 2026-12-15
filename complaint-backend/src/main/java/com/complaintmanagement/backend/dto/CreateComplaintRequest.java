package com.complaintmanagement.backend.dto;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Fields required to create a complaint.")
public record CreateComplaintRequest(
    @Schema(description = "Short complaint title.", maxLength = 150)
    @NotBlank @Size(max=150) String title,
    @Schema(description = "Complaint details.", maxLength = 5000)
    @NotBlank @Size(max=5000) String description,
    @Schema(description = "Complaint category.", maxLength = 80)
    @NotBlank @Size(max=80) String category
) {}
