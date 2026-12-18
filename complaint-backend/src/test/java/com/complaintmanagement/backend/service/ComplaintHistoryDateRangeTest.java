package com.complaintmanagement.backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.complaintmanagement.backend.model.Complaint;
import com.complaintmanagement.backend.repository.ComplaintRepository;
import com.complaintmanagement.backend.repository.SupportNotificationRepository;
import com.complaintmanagement.backend.repository.UserRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;

class ComplaintHistoryDateRangeTest {
    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private final UserRepository users = org.mockito.Mockito.mock(UserRepository.class);
    private final MongoTemplate mongoTemplate = org.mockito.Mockito.mock(MongoTemplate.class);
    private final ComplaintService service = new ComplaintService(
        org.mockito.Mockito.mock(ComplaintRepository.class),
        users,
        mongoTemplate,
        new SupportNotificationService(
            org.mockito.Mockito.mock(SupportNotificationRepository.class), users, mongoTemplate));

    @Test
    void todayRangeUsesIstCalendarStartAndNextDayExclusiveEnd() {
        Query query = new Query(service.closureDateCriteria(
            "TODAY", "", "", LocalDate.of(2026, 12, 16)));
        var dates = query.getQueryObject().get("closedAt", org.bson.Document.class);

        assertEquals(Instant.parse("2026-12-15T18:30:00Z"), dates.get("$gte"));
        assertEquals(Instant.parse("2026-12-16T18:30:00Z"), dates.get("$lt"));
    }

    @Test
    void customRangeIncludesTheEntireIstEndDate() {
        Criteria criteria = service.closureDateCriteria(
            "CUSTOM", "2026-12-01", "2026-12-02", LocalDate.of(2026, 12, 16));
        var dates = new Query(criteria).getQueryObject().get("closedAt", org.bson.Document.class);

        assertEquals(Instant.parse("2026-11-30T18:30:00Z"), dates.get("$gte"));
        assertEquals(Instant.parse("2026-12-02T18:30:00Z"), dates.get("$lt"));
    }
}
