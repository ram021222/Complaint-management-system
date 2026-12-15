package com.complaintmanagement.backend.dto;
import jakarta.validation.constraints.*;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Rating and comment for an owned complaint that is CLOSED.")
public record FeedbackRequest(
    @Schema(description = "Rating from 1 through 5.", minimum = "1", maximum = "5", example = "5")
    @NotNull @Min(1) @Max(5) Integer rating,
    @Schema(description = "Nonblank feedback comment.", maxLength = 2000)
    @NotBlank @Size(max=2000) String comment
) {}
