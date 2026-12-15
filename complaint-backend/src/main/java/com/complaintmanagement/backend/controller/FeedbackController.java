package com.complaintmanagement.backend.controller;

import com.complaintmanagement.backend.dto.FeedbackRequest;
import com.complaintmanagement.backend.model.Feedback;
import com.complaintmanagement.backend.service.FeedbackService;
import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/feedback")
@Tag(name = "Feedback", description = "Submit feedback for closed complaints.")
@SecurityRequirement(name = "bearerAuth")
public class FeedbackController {
    private final FeedbackService service;
    public FeedbackController(FeedbackService service) { this.service = service; }

    @PostMapping("/{complaintId}")
    @PreAuthorize("hasRole('USER')")
    @Operation(summary = "Submit complaint feedback", description = "USER owner only. Feedback is accepted once, after the complaint is CLOSED.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Feedback submitted."),
        @ApiResponse(responseCode = "400", description = "Invalid feedback or complaint is not CLOSED."),
        @ApiResponse(responseCode = "401", description = "Missing or invalid JWT."),
        @ApiResponse(responseCode = "403", description = "Caller does not own the complaint or lacks USER role."),
        @ApiResponse(responseCode = "404", description = "Complaint does not exist."),
        @ApiResponse(responseCode = "409", description = "Feedback already exists for this complaint.")
    })
    public Feedback submit(Authentication auth, @PathVariable String complaintId,
                           @Valid @RequestBody FeedbackRequest req) {
        return service.submit(auth.getName(), complaintId, req);
    }
}
