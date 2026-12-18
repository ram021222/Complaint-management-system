package com.complaintmanagement.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.complaintmanagement.backend.model.Complaint;
import com.complaintmanagement.backend.model.SupportNotification;
import com.complaintmanagement.backend.model.User;
import com.complaintmanagement.backend.model.UserRole;
import com.complaintmanagement.backend.repository.SupportNotificationRepository;
import com.complaintmanagement.backend.repository.UserRepository;
import com.complaintmanagement.backend.service.SupportNotificationService;
import com.mongodb.client.result.UpdateResult;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.mockito.ArgumentCaptor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

class SupportNotificationServiceTest {
    private final SupportNotificationRepository notifications = org.mockito.Mockito.mock(SupportNotificationRepository.class);
    private final UserRepository users = org.mockito.Mockito.mock(UserRepository.class);
    private final MongoTemplate mongoTemplate = org.mockito.Mockito.mock(MongoTemplate.class);
    private final SupportNotificationService service =
        new SupportNotificationService(notifications, users, mongoTemplate);

    @BeforeEach
    void acknowledgeNotificationUpserts() {
        when(mongoTemplate.upsert(any(Query.class), any(Update.class), eq(SupportNotification.class)))
            .thenReturn(UpdateResult.acknowledged(1L, 1L, null));
    }

    @Test
    void newComplaintPersistsOnlySupportNotificationsAndClearsPendingMarker() {
        User support = user("support-id", "support@example.test", UserRole.SUPPORT);
        when(users.findAll()).thenReturn(List.of(support, user("user-id", "user@example.test", UserRole.USER)));
        when(mongoTemplate.updateFirst(any(Query.class), any(Update.class), eq(Complaint.class)))
            .thenReturn(UpdateResult.acknowledged(1L, 1L, null));
        Complaint complaint = complaint();

        service.notifyNewComplaint(complaint);

        ArgumentCaptor<Query> query = ArgumentCaptor.forClass(Query.class);
        ArgumentCaptor<Update> update = ArgumentCaptor.forClass(Update.class);
        verify(mongoTemplate).upsert(query.capture(), update.capture(), eq(SupportNotification.class));
        assertTrue(query.getValue().getQueryObject().toString().contains("complaint-id:support-id"));
        assertTrue(update.getValue().getUpdateObject().containsKey("$setOnInsert"));
        assertFalse(update.getValue().getUpdateObject().containsKey("$set"));
        org.bson.Document values = update.getValue().getUpdateObject()
            .get("$setOnInsert", org.bson.Document.class);
        assertEquals("support-id", values.getString("recipientUserId"));
        assertEquals("complaint-id", values.getString("complaintId"));
        assertEquals("Network issue", values.getString("complaintTitle"));
        assertNotNull(values.get("createdAt"));
        assertFalse(complaint.isNotificationPending());
        verify(mongoTemplate).updateFirst(any(Query.class), any(Update.class), eq(Complaint.class));
    }

    @Test
    void repeatedDeliveryUsesTheSameIdempotentNotificationKey() {
        when(users.findAll()).thenReturn(List.of(user("support-id", "support@example.test", UserRole.SUPPORT)));
        when(mongoTemplate.updateFirst(any(Query.class), any(Update.class), eq(Complaint.class)))
            .thenReturn(UpdateResult.acknowledged(1L, 1L, null));
        Complaint complaint = complaint();

        service.notifyNewComplaint(complaint);
        complaint.setNotificationPending(true);
        service.notifyNewComplaint(complaint);

        ArgumentCaptor<Query> queries = ArgumentCaptor.forClass(Query.class);
        verify(mongoTemplate, times(2)).upsert(queries.capture(), any(Update.class), eq(SupportNotification.class));
        assertEquals(queries.getAllValues().get(0).getQueryObject(), queries.getAllValues().get(1).getQueryObject());
    }

    @Test
    void notificationPersistenceFailureLeavesComplaintPendingForRetry() {
        when(users.findAll()).thenReturn(List.of(user("support-id", "support@example.test", UserRole.SUPPORT)));
        when(mongoTemplate.upsert(any(Query.class), any(Update.class), eq(SupportNotification.class)))
            .thenThrow(new IllegalStateException("simulated persistence failure"));
        Complaint complaint = complaint();

        assertDoesNotThrow(() -> service.notifyNewComplaint(complaint));

        assertTrue(complaint.isNotificationPending());
        verify(mongoTemplate, never()).updateFirst(any(Query.class), any(Update.class), eq(Complaint.class));
    }

    @Test
    void retryLoadsPendingComplaintsAndDeliversThem() {
        when(users.findAll()).thenReturn(List.of(user("support-id", "support@example.test", UserRole.SUPPORT)));
        when(mongoTemplate.find(any(Query.class), eq(Complaint.class))).thenReturn(List.of(complaint()));
        when(mongoTemplate.updateFirst(any(Query.class), any(Update.class), eq(Complaint.class)))
            .thenReturn(UpdateResult.acknowledged(1L, 1L, null));

        service.retryPendingNotifications();

        verify(mongoTemplate).upsert(any(Query.class), any(Update.class), eq(SupportNotification.class));
        verify(mongoTemplate).updateFirst(any(Query.class), any(Update.class), eq(Complaint.class));
    }

    @Test
    void unreadCountIsScopedToTheAuthenticatedSupportUser() {
        User support = user("support-id", "support@example.test", UserRole.SUPPORT);
        when(users.findByEmail(support.getEmail())).thenReturn(Optional.of(support));
        when(notifications.countByRecipientUserIdAndReadAtIsNull(support.getId())).thenReturn(3L);

        assertEquals(3L, service.unreadCount(support.getEmail()));
    }

    @Test
    void markingReadIsIdempotentAndDoesNotSaveAgain() {
        User support = user("support-id", "support@example.test", UserRole.SUPPORT);
        SupportNotification notification = notification(support.getId());
        when(users.findByEmail(support.getEmail())).thenReturn(Optional.of(support));
        when(notifications.findById(notification.getId())).thenReturn(Optional.of(notification));
        when(notifications.save(any(SupportNotification.class))).thenAnswer(invocation -> invocation.getArgument(0));

        SupportNotification first = service.markRead(support.getEmail(), notification.getId());
        var firstReadAt = first.getReadAt();
        SupportNotification second = service.markRead(support.getEmail(), notification.getId());

        assertNotNull(firstReadAt);
        assertEquals(firstReadAt, second.getReadAt());
        verify(notifications, times(1)).save(notification);
    }

    @Test
    void notificationCanOnlyBeMarkedReadByItsRecipient() {
        User support = user("support-id", "support@example.test", UserRole.SUPPORT);
        SupportNotification notification = new SupportNotification();
        notification.setId("notification-id");
        notification.setRecipientUserId("another-support-id");
        when(users.findByEmail(support.getEmail())).thenReturn(Optional.of(support));
        when(notifications.findById("notification-id")).thenReturn(Optional.of(notification));

        assertThrows(org.springframework.web.server.ResponseStatusException.class,
            () -> service.markRead(support.getEmail(), "notification-id"));
    }

    @Test
    void nonSupportUsersCannotReadNotificationCount() {
        User user = user("user-id", "user@example.test", UserRole.USER);
        when(users.findByEmail(user.getEmail())).thenReturn(Optional.of(user));

        assertThrows(org.springframework.web.server.ResponseStatusException.class,
            () -> service.unreadCount(user.getEmail()));
    }

    private User user(String id, String email, UserRole role) {
        User user = new User();
        user.setId(id);
        user.setEmail(email);
        user.setRole(role);
        return user;
    }

    private Complaint complaint() {
        Complaint complaint = new Complaint();
        complaint.setId("complaint-id");
        complaint.setTitle("Network issue");
        complaint.setNotificationPending(true);
        return complaint;
    }

    private SupportNotification notification(String recipientId) {
        SupportNotification notification = new SupportNotification();
        notification.setId("notification-id");
        notification.setRecipientUserId(recipientId);
        notification.setComplaintId("complaint-id");
        return notification;
    }
}
