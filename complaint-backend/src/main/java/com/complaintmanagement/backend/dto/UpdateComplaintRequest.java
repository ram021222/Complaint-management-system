package com.complaintmanagement.backend.dto;
import com.complaintmanagement.backend.model.ComplaintStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
public record UpdateComplaintRequest(@NotNull ComplaintStatus status, @Size(max=1000) String supportNote) {}
