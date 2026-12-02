package com.complaintmanagement.backend.controller;

import com.complaintmanagement.backend.dto.*;
import com.complaintmanagement.backend.model.Complaint;
import com.complaintmanagement.backend.service.ComplaintService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/complaints")
public class ComplaintController {
    private final ComplaintService service;
    public ComplaintController(ComplaintService service) { this.service = service; }

    @PostMapping @PreAuthorize("hasRole('USER')")
    public Complaint create(Authentication auth, @Valid @RequestBody CreateComplaintRequest req) {
        return service.create(auth.getName(), req);
    }

    @GetMapping("/my") @PreAuthorize("hasRole('USER')")
    public List<Complaint> mine(Authentication auth) { return service.mine(auth.getName()); }

    @GetMapping("/{id}") @PreAuthorize("hasRole('USER')")
    public Complaint getMine(Authentication auth, @PathVariable String id) { return service.getMine(auth.getName(), id); }

    @PutMapping("/{id}/reopen") @PreAuthorize("hasRole('USER')")
    public Complaint reopen(Authentication auth, @PathVariable String id) { return service.reopen(auth.getName(), id); }

    @GetMapping @PreAuthorize("hasRole('SUPPORT')")
    public List<Complaint> all() { return service.all(); }

    @PutMapping("/{id}/status") @PreAuthorize("hasRole('SUPPORT')")
    public Complaint update(@PathVariable String id, @Valid @RequestBody UpdateComplaintRequest req) {
        return service.update(id, req);
    }
}
