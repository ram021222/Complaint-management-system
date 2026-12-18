package com.complaintmanagement.backend.controller;

import com.complaintmanagement.backend.model.SupportNotification;
import com.complaintmanagement.backend.service.SupportNotificationService;
import java.util.List;
import java.util.Map;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/support/notifications")
@PreAuthorize("hasRole('SUPPORT')")
public class SupportNotificationController {
    private final SupportNotificationService notifications;

    public SupportNotificationController(SupportNotificationService notifications) {
        this.notifications = notifications;
    }

    @GetMapping
    public List<SupportNotification> list(Authentication authentication) {
        return notifications.list(authentication.getName());
    }

    @GetMapping("/unread-count")
    public Map<String, Long> unreadCount(Authentication authentication) {
        return Map.of("count", notifications.unreadCount(authentication.getName()));
    }

    @PutMapping("/{id}/read")
    public SupportNotification markRead(Authentication authentication, @PathVariable String id) {
        return notifications.markRead(authentication.getName(), id);
    }
}
