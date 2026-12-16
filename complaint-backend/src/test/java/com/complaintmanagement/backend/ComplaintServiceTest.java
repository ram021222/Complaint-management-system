package com.complaintmanagement.backend;

import com.complaintmanagement.backend.dto.UpdateComplaintRequest;
import com.complaintmanagement.backend.model.*;
import com.complaintmanagement.backend.repository.ComplaintRepository;
import com.complaintmanagement.backend.repository.UserRepository;
import com.complaintmanagement.backend.service.ComplaintService;
import org.junit.jupiter.api.Test;
import java.time.Instant;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ComplaintServiceTest {
    private final ComplaintRepository complaints = mock(ComplaintRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final ComplaintService service = new ComplaintService(complaints, users);

    @Test
    void reopeningClosedComplaintClearsClosedAt() {
        User owner = user("owner-id", "owner@example.com", UserRole.USER);
        Complaint complaint = complaint(owner, ComplaintStatus.CLOSED);
        complaint.setClosedAt(Instant.now());
        when(complaints.findById("complaint-id")).thenReturn(Optional.of(complaint));
        when(users.findByEmail(owner.getEmail())).thenReturn(Optional.of(owner));
        when(complaints.save(any(Complaint.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Complaint reopened = service.reopen(owner.getEmail(), "complaint-id");

        assertEquals(ComplaintStatus.REOPENED, reopened.getStatus());
        assertNull(reopened.getClosedAt());
        assertNotNull(reopened.getUpdatedAt());
    }

    @Test
    void supportStatusUpdatePersistsSupportNoteAndHandler() {
        User owner = user("owner-id", "owner@example.com", UserRole.USER);
        User support = user("support-id", "support@example.com", UserRole.SUPPORT);
        Complaint complaint = complaint(owner, ComplaintStatus.OPEN);
        when(complaints.findById("complaint-id")).thenReturn(Optional.of(complaint));
        when(users.findByEmail(support.getEmail())).thenReturn(Optional.of(support));
        when(complaints.save(any(Complaint.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Complaint updated = service.update(support.getEmail(), "complaint-id",
            new UpdateComplaintRequest(ComplaintStatus.CLOSED, "Issue resolved"));

        assertEquals(ComplaintStatus.CLOSED, updated.getStatus());
        assertEquals("Issue resolved", updated.getSupportNote());
        assertEquals(support.getId(), updated.getHandledBy());
        assertNotNull(updated.getUpdatedAt());
        assertNotNull(updated.getClosedAt());
    }

    private User user(String id, String email, UserRole role) {
        User user = new User();
        user.setId(id);
        user.setEmail(email);
        user.setRole(role);
        return user;
    }

    private Complaint complaint(User owner, ComplaintStatus status) {
        Complaint complaint = new Complaint();
        complaint.setId("complaint-id");
        complaint.setUserId(owner.getId());
        complaint.setUserEmail(owner.getEmail());
        complaint.setStatus(status);
        return complaint;
    }
}
