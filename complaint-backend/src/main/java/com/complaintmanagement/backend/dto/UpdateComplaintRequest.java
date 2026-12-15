package com.complaintmanagement.backend.dto;
import com.complaintmanagement.backend.model.ComplaintStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Status and optional support note set by a SUPPORT user.")
public record UpdateComplaintRequest(
    @Schema(description = "New status.", example = "IN_PROGRESS")
    @NotNull ComplaintStatus status,
    @Schema(description = "Support note.", maxLength = 1000)
    @Size(max=1000) String supportNote
) {}
