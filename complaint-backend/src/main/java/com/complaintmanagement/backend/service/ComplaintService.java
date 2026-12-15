package com.complaintmanagement.backend.service;

import com.complaintmanagement.backend.dto.*;
import com.complaintmanagement.backend.model.*;
import com.complaintmanagement.backend.repository.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

@Service
public class ComplaintService {
    private final ComplaintRepository complaints;
    private final UserRepository users;
    public ComplaintService(ComplaintRepository complaints, UserRepository users) {
        this.complaints = complaints; this.users = users;
    }

    public Complaint create(String email, CreateComplaintRequest req) {
        User user = user(email);
        Complaint c = new Complaint();
        c.setTitle(req.title()); c.setDescription(req.description()); c.setCategory(req.category());
        c.setUserId(user.getId()); c.setUserEmail(user.getEmail());
        c.setStatus(ComplaintStatus.OPEN); c.setCreatedAt(LocalDateTime.now()); c.setUpdatedAt(LocalDateTime.now());
        return complaints.save(c);
    }

    public List<Complaint> mine(String email) {
        User user = user(email);
        return complaints.findByUserIdOrderByCreatedAtDesc(user.getId());
    }

    public List<Complaint> all() { return complaints.findAll(); }

    public Complaint getMine(String email, String id) {
        User user = user(email);
        Complaint c = get(id);
        if (!Objects.equals(c.getUserId(), user.getId()))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You cannot access this complaint");
        return c;
    }

    public Complaint update(String supportEmail, String id, UpdateComplaintRequest req) {
        User support = user(supportEmail);
        if (support.getRole() != UserRole.SUPPORT)
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only support users can update complaints");
        Complaint c = get(id);
        LocalDateTime now = LocalDateTime.now();
        c.setStatus(req.status());
        c.setSupportNote(req.supportNote());
        c.setHandledBy(support.getId());
        c.setUpdatedAt(now);
        c.setClosedAt(req.status() == ComplaintStatus.CLOSED ? now : null);
        return complaints.save(c);
    }

    public Complaint reopen(String email, String id) {
        Complaint c = getMine(email, id);
        if (c.getStatus() != ComplaintStatus.RESOLVED && c.getStatus() != ComplaintStatus.CLOSED)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only resolved or closed complaints can be reopened");
        c.setStatus(ComplaintStatus.REOPENED); c.setUpdatedAt(LocalDateTime.now());
        c.setClosedAt(null);
        return complaints.save(c);
    }

    private Complaint get(String id) {
        return complaints.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Complaint not found"));
    }
    private User user(String email) {
        return users.findByEmail(email).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
    }
}
