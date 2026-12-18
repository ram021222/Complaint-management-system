package com.complaintmanagement.backend.controller;

import com.complaintmanagement.backend.dto.*;
import com.complaintmanagement.backend.model.Complaint;
import com.complaintmanagement.backend.service.ComplaintService;
import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/complaints")
@Tag(name = "Complaints", description = "Create, view, reopen, and manage complaints.")
@SecurityRequirement(name = "bearerAuth")
public class ComplaintController {
    private final ComplaintService service;
    public ComplaintController(ComplaintService service) { this.service = service; }

    @PostMapping
    @PreAuthorize("hasRole('USER')")
    @Operation(summary = "Create a complaint", description = "USER only. The authenticated user is set as the owner.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Complaint created with OPEN status."),
        @ApiResponse(responseCode = "400", description = "Request validation failed."),
        @ApiResponse(responseCode = "401", description = "Missing or invalid JWT."),
        @ApiResponse(responseCode = "403", description = "Caller does not have the USER role.")
    })
    public Complaint create(Authentication auth, @Valid @RequestBody CreateComplaintRequest req) {
        return service.create(auth.getName(), req);
    }

    @GetMapping("/my")
    @PreAuthorize("hasRole('USER')")
    @Operation(summary = "List my complaints", description = "USER only. Returns complaints owned by the authenticated user.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Owned complaints returned."),
        @ApiResponse(responseCode = "401", description = "Missing or invalid JWT."),
        @ApiResponse(responseCode = "403", description = "Caller does not have the USER role.")
    })
    public List<Complaint> mine(Authentication auth) { return service.mine(auth.getName()); }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('USER')")
    @Operation(summary = "Get an owned complaint", description = "USER only. The caller must own the complaint.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Complaint returned."),
        @ApiResponse(responseCode = "401", description = "Missing or invalid JWT."),
        @ApiResponse(responseCode = "403", description = "Caller does not own the complaint or lacks USER role."),
        @ApiResponse(responseCode = "404", description = "Complaint does not exist.")
    })
    public Complaint getMine(Authentication auth, @PathVariable String id) { return service.getMine(auth.getName(), id); }

    @GetMapping("/{id}/support")
    @PreAuthorize("hasRole('SUPPORT')")
    @Operation(summary = "Get complaint for support", description = "SUPPORT only.")
    public Complaint getForSupport(Authentication auth, @PathVariable String id) {
        return service.getForSupport(auth.getName(), id);
    }

    @PutMapping("/{id}/reopen")
    @PreAuthorize("hasRole('USER')")
    @Operation(summary = "Reopen a complaint", description = "USER owner only. Only RESOLVED or CLOSED complaints can be reopened.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Complaint reopened."),
        @ApiResponse(responseCode = "400", description = "Complaint is not RESOLVED or CLOSED."),
        @ApiResponse(responseCode = "401", description = "Missing or invalid JWT."),
        @ApiResponse(responseCode = "403", description = "Caller does not own the complaint or lacks USER role."),
        @ApiResponse(responseCode = "404", description = "Complaint does not exist.")
    })
    public Complaint reopen(Authentication auth, @PathVariable String id) { return service.reopen(auth.getName(), id); }

    @GetMapping
    @PreAuthorize("hasRole('SUPPORT')")
    @Operation(summary = "List all complaints", description = "SUPPORT only.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "All complaints returned."),
        @ApiResponse(responseCode = "401", description = "Missing or invalid JWT."),
        @ApiResponse(responseCode = "403", description = "Caller does not have the SUPPORT role.")
    })
    public List<Complaint> all() { return service.all(); }

    @GetMapping("/support/active")
    @PreAuthorize("hasRole('SUPPORT')")
    @Operation(summary = "List active complaints", description = "SUPPORT only. Returns paginated complaints not yet closed.")
    public ComplaintPageResponse active(@RequestParam(defaultValue = "0") int page,
                                        @RequestParam(defaultValue = "25") int size) {
        return service.activeComplaints(page, size);
    }

    @GetMapping("/history/closed")
    @PreAuthorize("hasRole('SUPPORT')")
    @Operation(summary = "List closed complaint history", description = "SUPPORT only. Supports search, filtering, sorting, and pagination.")
    public ComplaintPageResponse closedHistory(
        @RequestParam(defaultValue = "") String search,
        @RequestParam(defaultValue = "") String category,
        @RequestParam(defaultValue = "") String submitter,
        @RequestParam(defaultValue = "ALL") String closureRange,
        @RequestParam(defaultValue = "") String from,
        @RequestParam(defaultValue = "") String to,
        @RequestParam(defaultValue = "CLOSED_DESC") String sort,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "10") int size
    ) {
        return service.closedHistory(search, category, submitter, closureRange, from, to, sort, page, size);
    }

    @PutMapping("/{id}/status")
    @PreAuthorize("hasRole('SUPPORT')")
    @Operation(summary = "Update complaint status", description = "SUPPORT only. Updates status and support note.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Complaint updated."),
        @ApiResponse(responseCode = "400", description = "Request validation failed."),
        @ApiResponse(responseCode = "401", description = "Missing or invalid JWT."),
        @ApiResponse(responseCode = "403", description = "Caller does not have the SUPPORT role."),
        @ApiResponse(responseCode = "404", description = "Complaint does not exist.")
    })
    public Complaint update(Authentication auth, @PathVariable String id, @Valid @RequestBody UpdateComplaintRequest req) {
        return service.update(auth.getName(), id, req);
    }
}
