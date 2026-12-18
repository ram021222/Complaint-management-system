package com.complaintmanagement.backend.repository;

import com.complaintmanagement.backend.model.SupportNotification;
import java.util.List;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface SupportNotificationRepository extends MongoRepository<SupportNotification, String> {
    List<SupportNotification> findByRecipientUserIdOrderByCreatedAtDesc(String recipientUserId);
    long countByRecipientUserIdAndReadAtIsNull(String recipientUserId);
}
