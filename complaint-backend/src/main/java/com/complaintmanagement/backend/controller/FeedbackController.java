package com.complaintmanagement.backend.controller;

import com.complaintmanagement.backend.dto.FeedbackRequest;
import com.complaintmanagement.backend.model.Feedback;
import com.complaintmanagement.backend.service.FeedbackService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/feedback")
public class FeedbackController {
    private final FeedbackService service;
    public FeedbackController(FeedbackService service) { this.service = service; }

    @PostMapping("/{complaintId}") @PreAuthorize("hasRole('USER')")
    public Feedback submit(Authentication auth, @PathVariable String complaintId,
                           @Valid @RequestBody FeedbackRequest req) {
        return service.submit(auth.getName(), complaintId, req);
    }
}
