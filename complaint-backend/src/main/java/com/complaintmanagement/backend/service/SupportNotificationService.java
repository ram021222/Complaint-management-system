package com.complaintmanagement.backend.service;

import com.complaintmanagement.backend.model.Complaint;
import com.complaintmanagement.backend.model.SupportNotification;
import com.complaintmanagement.backend.model.User;
import com.complaintmanagement.backend.model.UserRole;
import com.complaintmanagement.backend.repository.SupportNotificationRepository;
import com.complaintmanagement.backend.repository.UserRepository;
import com.mongodb.client.result.UpdateResult;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class SupportNotificationService {
    private static final Logger logger = LoggerFactory.getLogger(SupportNotificationService.class);
    private final SupportNotificationRepository notifications;
    private final UserRepository users;
    private final MongoTemplate mongoTemplate;

    public SupportNotificationService(SupportNotificationRepository notifications, UserRepository users,
                                      MongoTemplate mongoTemplate) {
        this.notifications = notifications;
        this.users = users;
        this.mongoTemplate = mongoTemplate;
    }

    public void notifyNewComplaint(Complaint complaint) {
        deliverPending(complaint);
    }

    @Scheduled(
        fixedDelayString = "${app.support-notifications.retry-delay-ms:60000}",
        initialDelayString = "${app.support-notifications.retry-initial-delay-ms:60000}"
    )
    public void retryPendingNotifications() {
        List<Complaint> pending;
        try {
            pending = mongoTemplate.find(
                Query.query(Criteria.where("notificationPending").is(true)), Complaint.class);
        } catch (RuntimeException exception) {
            logger.error("Could not load pending support notifications for retry", exception);
            return;
        }
        pending.forEach(this::deliverPending);
    }

    private void deliverPending(Complaint complaint) {
        if (!complaint.isNotificationPending()) return;
        try {
            String complaintId = complaint.getId();
            if (complaintId == null) throw new IllegalStateException("Cannot notify about an unsaved complaint");

            List<User> supportUsers = users.findAll().stream()
                .filter(user -> user.getRole() == UserRole.SUPPORT)
                .toList();
            for (User support : supportUsers) {
                String recipientId = support.getId();
                if (recipientId == null) throw new IllegalStateException("Support recipient has no identifier");
                String notificationId = complaintId + ":" + recipientId;
                Query notificationQuery = Query.query(Criteria.where("_id").is(notificationId));
                Update notificationUpdate = new Update()
                    .setOnInsert("recipientUserId", recipientId)
                    .setOnInsert("complaintId", complaintId)
                    .setOnInsert("complaintTitle", complaint.getTitle())
                    .setOnInsert("createdAt", Instant.now());
                try {
                    UpdateResult notificationResult = mongoTemplate.upsert(
                        notificationQuery, notificationUpdate, SupportNotification.class);
                    if (!notificationResult.wasAcknowledged())
                        throw new IllegalStateException("Could not acknowledge support notification persistence");
                } catch (DuplicateKeyException exception) {
                    SupportNotification existing = notifications.findById(notificationId)
                        .orElseThrow(() -> exception);
                    if (!complaintId.equals(existing.getComplaintId())
                            || !recipientId.equals(existing.getRecipientUserId())) {
                        throw new IllegalStateException("Support notification identifier conflict", exception);
                    }
                }
            }

            Query pendingQuery = Query.query(
                Criteria.where("_id").is(complaintId).and("notificationPending").is(true));
            UpdateResult result = mongoTemplate.updateFirst(
                pendingQuery, new Update().set("notificationPending", false), Complaint.class);
            if (!result.wasAcknowledged())
                throw new IllegalStateException("Could not acknowledge support notification delivery");
            complaint.setNotificationPending(false);
        } catch (RuntimeException exception) {
            logger.error("Support notifications remain pending for complaint {}", complaint.getId(), exception);
        }
    }

    public List<SupportNotification> list(String email) {
        User user = supportUser(email);
        return notifications.findByRecipientUserIdOrderByCreatedAtDesc(user.getId());
    }

    public long unreadCount(String email) {
        User user = supportUser(email);
        return notifications.countByRecipientUserIdAndReadAtIsNull(user.getId());
    }

    public SupportNotification markRead(String email, String notificationId) {
        User user = supportUser(email);
        SupportNotification notification = notifications.findById(notificationId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Notification not found"));
        if (!user.getId().equals(notification.getRecipientUserId()))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Notification does not belong to this support user");
        if (notification.getReadAt() == null) {
            notification.setReadAt(Instant.now());
            return notifications.save(notification);
        }
        return notification;
    }

    private User supportUser(String email) {
        User user = users.findByEmail(email)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Support user not found"));
        if (user.getRole() != UserRole.SUPPORT)
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Support role required");
        return user;
    }
}
