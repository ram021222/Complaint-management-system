package com.complaintmanagement.backend.service;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.complaintmanagement.backend.model.Complaint;
import com.mongodb.client.result.UpdateResult;
import java.time.Duration;
import java.time.Instant;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

class ComplaintEscalationSchedulerTest {
    private final MongoTemplate mongoTemplate = org.mockito.Mockito.mock(MongoTemplate.class);
    private final ComplaintEscalationScheduler scheduler = new ComplaintEscalationScheduler(mongoTemplate);

    @Test
    void onlyComplaintsStrictlyOlderThanFortyEightHoursAreSelected() {
        Instant now = Instant.parse("2026-12-16T12:00:00Z");
        when(mongoTemplate.updateMulti(any(Query.class), any(Update.class), eq(Complaint.class)))
            .thenReturn(UpdateResult.acknowledged(1, 1L, null));

        scheduler.markStaleComplaints(now);

        ArgumentCaptor<Query> query = ArgumentCaptor.forClass(Query.class);
        ArgumentCaptor<Update> update = ArgumentCaptor.forClass(Update.class);
        verify(mongoTemplate).updateMulti(query.capture(), update.capture(), eq(Complaint.class));
        Document filter = query.getValue().getQueryObject();
        assertTrue(hasStrictCutoff(filter, "statusSince", now.minus(Duration.ofHours(48))));
        assertTrue(filter.toString().contains("REOPENED"));
        assertTrue(filter.toString().contains("OPEN"));
        assertTrue(update.getValue().getUpdateObject().toString().contains("INCOMPLETE"));
    }

    private boolean hasStrictCutoff(Object value, String field, Instant cutoff) {
        if (value instanceof Document document) {
            Object condition = document.get(field);
            if (condition instanceof Document comparison && cutoff.equals(comparison.get("$lt"))) return true;
            for (Object child : document.values()) {
                if (hasStrictCutoff(child, field, cutoff)) return true;
            }
        } else if (value instanceof Iterable<?> values) {
            for (Object child : values) {
                if (hasStrictCutoff(child, field, cutoff)) return true;
            }
        }
        return false;
    }
}
