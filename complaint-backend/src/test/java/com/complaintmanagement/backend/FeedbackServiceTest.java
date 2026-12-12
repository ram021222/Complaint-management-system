package com.complaintmanagement.backend;

import com.complaintmanagement.backend.dto.FeedbackRequest;
import com.complaintmanagement.backend.model.*;
import com.complaintmanagement.backend.repository.ComplaintRepository;
import com.complaintmanagement.backend.repository.FeedbackRepository;
import com.complaintmanagement.backend.repository.UserRepository;
import com.complaintmanagement.backend.service.FeedbackService;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.web.server.ResponseStatusException;
import java.util.Optional;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class FeedbackServiceTest {
    private final UserRepository users = mock(UserRepository.class);
    private final ComplaintRepository complaints = mock(ComplaintRepository.class);
    private final FeedbackRepository feedbacks = mock(FeedbackRepository.class);
    private final FeedbackService service = new FeedbackService(complaints, feedbacks, users);

    @ParameterizedTest
    @EnumSource(value = ComplaintStatus.class, names = {"OPEN", "IN_PROGRESS"})
    void rejectsFeedbackBeforeComplaintIsClosed(ComplaintStatus status) {
        User user = ownedUser();
        Complaint complaint = ownedComplaint(user, status);
        when(users.findByEmail("user@example.com")).thenReturn(Optional.of(user));
        when(complaints.findById("c1")).thenReturn(Optional.of(complaint));

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
            () -> service.submit("user@example.com", "c1", new FeedbackRequest(5, "Resolved")));

        assertEquals(400, error.getStatusCode().value());
        verify(feedbacks, never()).save(any(Feedback.class));
    }

    @Test
    void rejectsFeedbackFromSomeoneWhoDoesNotOwnTheComplaint() {
        User user = ownedUser();
        Complaint complaint = ownedComplaint(user, ComplaintStatus.CLOSED);
        complaint.setUserId("another-user");
        when(users.findByEmail("user@example.com")).thenReturn(Optional.of(user));
        when(complaints.findById("c1")).thenReturn(Optional.of(complaint));

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
            () -> service.submit("user@example.com", "c1", new FeedbackRequest(5, "Resolved")));

        assertEquals(403, error.getStatusCode().value());
        verify(feedbacks, never()).save(any(Feedback.class));
    }

    @Test
    void rejectsDuplicateFeedback() {
        User user = ownedUser();
        Complaint complaint = ownedComplaint(user, ComplaintStatus.CLOSED);
        Feedback existing = new Feedback();
        existing.setComplaintId("c1");
        when(users.findByEmail("user@example.com")).thenReturn(Optional.of(user));
        when(complaints.findById("c1")).thenReturn(Optional.of(complaint));
        when(feedbacks.findByComplaintId("c1")).thenReturn(Optional.of(existing));

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
            () -> service.submit("user@example.com", "c1", new FeedbackRequest(5, "Resolved")));

        assertEquals(409, error.getStatusCode().value());
        verify(feedbacks, never()).save(any(Feedback.class));
    }

    @Test
    void mapsConcurrentDuplicateKeyToConflict() {
        User user = ownedUser();
        Complaint complaint = ownedComplaint(user, ComplaintStatus.CLOSED);
        when(users.findByEmail("user@example.com")).thenReturn(Optional.of(user));
        when(complaints.findById("c1")).thenReturn(Optional.of(complaint));
        when(feedbacks.findByComplaintId("c1")).thenReturn(Optional.empty());
        when(feedbacks.save(any(Feedback.class))).thenThrow(new DuplicateKeyException("duplicate complaintId"));

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
            () -> service.submit("user@example.com", "c1", new FeedbackRequest(5, "Resolved")));

        assertEquals(409, error.getStatusCode().value());
    }

    @Test
    void acceptsFeedbackOnlyForClosedOwnedComplaint() {
        User user = ownedUser();
        Complaint complaint = ownedComplaint(user, ComplaintStatus.CLOSED);
        when(users.findByEmail("user@example.com")).thenReturn(Optional.of(user));
        when(complaints.findById("c1")).thenReturn(Optional.of(complaint));
        when(feedbacks.findByComplaintId("c1")).thenReturn(Optional.empty());
        when(feedbacks.save(any(Feedback.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Feedback feedback = service.submit("user@example.com", "c1", new FeedbackRequest(5, "Resolved"));

        assertEquals("c1", feedback.getComplaintId());
        assertEquals(user.getId(), feedback.getUserId());
        assertEquals(5, feedback.getRating());
    }

    private User ownedUser() {
        User user = new User();
        user.setId("u1");
        user.setEmail("user@example.com");
        user.setRole(UserRole.USER);
        return user;
    }

    private Complaint ownedComplaint(User user, ComplaintStatus status) {
        Complaint complaint = new Complaint();
        complaint.setId("c1");
        complaint.setUserId(user.getId());
        complaint.setStatus(status);
        return complaint;
    }
}
