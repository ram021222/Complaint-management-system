package com.complaintmanagement.backend;

import com.complaintmanagement.backend.dto.CreateComplaintRequest;
import com.complaintmanagement.backend.dto.UpdateComplaintRequest;
import com.complaintmanagement.backend.model.*;
import com.complaintmanagement.backend.repository.ComplaintRepository;
import com.complaintmanagement.backend.repository.UserRepository;
import com.complaintmanagement.backend.repository.SupportNotificationRepository;
import com.complaintmanagement.backend.service.ComplaintService;
import com.complaintmanagement.backend.service.SupportNotificationService;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.junit.jupiter.api.Test;
import java.time.Instant;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ComplaintServiceTest {
    private final ComplaintRepository complaints = mock(ComplaintRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final MongoTemplate mongoTemplate = mock(MongoTemplate.class);
    private final SupportNotificationRepository notificationRepository = mock(SupportNotificationRepository.class);
    private final SupportNotificationService notificationService =
        new SupportNotificationService(notificationRepository, users, mongoTemplate);
    private final ComplaintService service = new ComplaintService(complaints, users, mongoTemplate, notificationService);

    @Test
    void complaintRemainsCreatedWhenNotificationPersistenceFails() {
        User owner = user("owner-id", "owner@example.com", UserRole.USER);
        User support = user("support-id", "support@example.com", UserRole.SUPPORT);
        when(users.findByEmail(owner.getEmail())).thenReturn(Optional.of(owner));
        when(users.findAll()).thenReturn(java.util.List.of(support));
        when(complaints.save(any(Complaint.class))).thenAnswer(invocation -> {
            Complaint saved = invocation.getArgument(0);
            saved.setId("complaint-id");
            return saved;
        });
        when(mongoTemplate.upsert(any(Query.class), any(), eq(SupportNotification.class)))
            .thenThrow(new IllegalStateException("simulated notification outage"));

        Complaint created = service.create(owner.getEmail(),
            new CreateComplaintRequest("Water leak", "Pipe leak", "Maintenance"));

        assertEquals("complaint-id", created.getId());
        assertEquals(ComplaintStatus.OPEN, created.getStatus());
        assertTrue(created.isNotificationPending());
        verify(complaints).save(any(Complaint.class));
    }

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
        assertEquals(reopened.getUpdatedAt(), reopened.getStatusSince());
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
        assertEquals(updated.getUpdatedAt(), updated.getStatusSince());
        assertNotNull(updated.getClosedAt());
    }

    @Test
    void updatingClosedComplaintDoesNotResetItsClosureOrStatusAge() {
        User support = user("support-id", "support@example.com", UserRole.SUPPORT);
        Complaint complaint = complaint(user("owner-id", "owner@example.com", UserRole.USER), ComplaintStatus.CLOSED);
        Instant closedAt = Instant.parse("2026-12-01T10:00:00Z");
        Instant statusSince = Instant.parse("2026-11-30T10:00:00Z");
        complaint.setClosedAt(closedAt);
        complaint.setStatusSince(statusSince);
        when(complaints.findById("complaint-id")).thenReturn(Optional.of(complaint));
        when(users.findByEmail(support.getEmail())).thenReturn(Optional.of(support));
        when(complaints.save(any(Complaint.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Complaint updated = service.update(support.getEmail(), "complaint-id",
            new UpdateComplaintRequest(ComplaintStatus.CLOSED, "Additional note"));

        assertEquals(closedAt, updated.getClosedAt());
        assertEquals(statusSince, updated.getStatusSince());
    }

    @Test
    void closedHistoryRejectsUnsafePageSizeAndSort() {
        assertThrows(org.springframework.web.server.ResponseStatusException.class,
            () -> service.closedHistory("", "", "", "ALL", "", "", "CLOSED_DESC", 0, 101));
        assertThrows(org.springframework.web.server.ResponseStatusException.class,
            () -> service.closedHistory("", "", "", "ALL", "", "", "UNSAFE", 0, 10));
        assertThrows(org.springframework.web.server.ResponseStatusException.class,
            () -> service.closedHistory("x".repeat(255), "", "", "ALL", "", "", "CLOSED_DESC", 0, 10));
        assertThrows(org.springframework.web.server.ResponseStatusException.class,
            () -> service.closedHistory("", "x".repeat(81), "", "ALL", "", "", "CLOSED_DESC", 0, 10));
        assertThrows(org.springframework.web.server.ResponseStatusException.class,
            () -> service.closedHistory("", "", "x".repeat(255), "ALL", "", "", "CLOSED_DESC", 0, 10));
    }

    @Test
    void closedHistoryRejectsInvalidCustomDateRange() {
        assertThrows(org.springframework.web.server.ResponseStatusException.class,
            () -> service.closedHistory("", "", "", "CUSTOM", "2026-12-20", "2026-12-10", "CLOSED_DESC", 0, 10));
        assertThrows(org.springframework.web.server.ResponseStatusException.class,
            () -> service.closedHistory("", "", "", "CUSTOM", "", "", "CLOSED_DESC", 0, 10));
    }

    @Test
    void closedHistorySupportsFiltersPaginationAndCount() {
        when(mongoTemplate.count(any(Query.class), eq(Complaint.class))).thenReturn(1L);
        Complaint complaint = complaint(user("owner-id", "owner@example.test", UserRole.USER), ComplaintStatus.CLOSED);
        complaint.setClosedAt(Instant.now());
        when(mongoTemplate.find(any(Query.class), eq(Complaint.class))).thenReturn(java.util.List.of(complaint));

        var page = service.closedHistory(
            "broken", "Maintenance", "owner@example.test", "30_DAYS",
            "", "", "UPDATED_DESC", 1, 25);

        assertEquals(1, page.content().size());
        assertEquals(1, page.page());
        assertEquals(25, page.size());
        assertEquals(1L, page.totalElements());
        assertEquals(1, page.totalPages());
    }

    @Test
    void closedHistorySearchConvertsMongoIdToTextForSubstringMatching() {
        when(mongoTemplate.count(any(Query.class), eq(Complaint.class))).thenReturn(0L);
        when(mongoTemplate.find(any(Query.class), eq(Complaint.class))).thenReturn(java.util.List.of());

        service.closedHistory("507f1f77", "Electricity", "submitter@example.test",
            "ALL", "", "", "CLOSED_DESC", 0, 10);

        org.mockito.ArgumentCaptor<Query> query = org.mockito.ArgumentCaptor.forClass(Query.class);
        verify(mongoTemplate).count(query.capture(), eq(Complaint.class));
        assertTrue(query.getValue().getQueryObject().toString().contains("$toString"));
        assertTrue(query.getValue().getQueryObject().toString().contains("$_id"));
        assertTrue(query.getValue().getQueryObject().toString().contains("userEmail"));
        assertTrue(query.getValue().getQueryObject().toString().contains("Electricity"));
    }

    @Test
    void closedHistoryOtherFilterIncludesOtherAndLegacyCustomValues() {
        when(mongoTemplate.count(any(Query.class), eq(Complaint.class))).thenReturn(0L);
        when(mongoTemplate.find(any(Query.class), eq(Complaint.class))).thenReturn(java.util.List.of());

        service.closedHistory("", "__OTHER__", "", "ALL", "", "", "CLOSED_DESC", 0, 10);

        org.mockito.ArgumentCaptor<Query> query = org.mockito.ArgumentCaptor.forClass(Query.class);
        verify(mongoTemplate).count(query.capture(), eq(Complaint.class));
        String queryText = query.getValue().getQueryObject().toString();
        assertTrue(queryText.contains("$nor"));
        assertTrue(queryText.contains("Other"));
        assertTrue(queryText.contains("Internet / Wi-Fi"));
    }

    @Test
    void closedHistorySortAndPaginationAreWhitelistedAndDeterministic() {
        when(mongoTemplate.count(any(Query.class), eq(Complaint.class))).thenReturn(101L);
        when(mongoTemplate.find(any(Query.class), eq(Complaint.class))).thenReturn(java.util.List.of());

        var result = service.closedHistory("", "", "", "ALL", "", "", "UPDATED_ASC", 2, 25);

        org.mockito.ArgumentCaptor<Query> query = org.mockito.ArgumentCaptor.forClass(Query.class);
        verify(mongoTemplate).find(query.capture(), eq(Complaint.class));
        assertEquals(50, query.getValue().getSkip());
        assertEquals(25, query.getValue().getLimit());
        assertEquals(5, result.totalPages());
        assertTrue(query.getValue().getSortObject().containsKey("_id"));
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
