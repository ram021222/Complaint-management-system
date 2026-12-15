package com.complaintmanagement.backend.service;

import com.complaintmanagement.backend.dto.FeedbackRequest;
import com.complaintmanagement.backend.model.*;
import com.complaintmanagement.backend.repository.*;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import java.time.LocalDateTime;
import java.util.Objects;

@Service
public class FeedbackService {
    private final ComplaintRepository complaints;
    private final FeedbackRepository feedbacks;
    private final UserRepository users;

    public FeedbackService(ComplaintRepository complaints, FeedbackRepository feedbacks, UserRepository users) {
        this.complaints = complaints; this.feedbacks = feedbacks; this.users = users;
    }

    public Feedback submit(String email, String complaintId, FeedbackRequest req) {
        User user = users.findByEmail(email).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        Complaint c = complaints.findById(complaintId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Complaint not found"));
        if (!Objects.equals(c.getUserId(), user.getId()))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You cannot submit feedback for this complaint");
        if (c.getStatus() != ComplaintStatus.CLOSED)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Feedback is allowed only after the complaint is CLOSED");
        if (feedbacks.findByComplaintId(complaintId).isPresent())
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Feedback already submitted");
        Feedback f = new Feedback();
        f.setComplaintId(complaintId); f.setUserId(user.getId());
        f.setRating(req.rating()); f.setComment(req.comment()); f.setCreatedAt(LocalDateTime.now());
        try {
            return feedbacks.save(f);
        } catch (DuplicateKeyException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Feedback already submitted", exception);
        }
    }
}
