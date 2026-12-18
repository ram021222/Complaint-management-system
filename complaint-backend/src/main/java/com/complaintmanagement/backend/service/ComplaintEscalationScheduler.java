package com.complaintmanagement.backend.service;

import com.complaintmanagement.backend.model.Complaint;
import com.complaintmanagement.backend.model.ComplaintStatus;
import java.time.Duration;
import java.time.Instant;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class ComplaintEscalationScheduler {
    private static final Duration OPEN_LIMIT = Duration.ofHours(48);
    private final MongoTemplate mongoTemplate;

    public ComplaintEscalationScheduler(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Scheduled(fixedDelayString = "${app.complaints.incomplete-scan-ms:60000}")
    public void markStaleComplaints() {
        markStaleComplaints(Instant.now());
    }

    long markStaleComplaints(Instant now) {
        Instant cutoff = now.minus(OPEN_LIMIT);
        Criteria staleOpen = new Criteria().andOperator(
            Criteria.where("status").is(ComplaintStatus.OPEN), statusAgeCriteria(cutoff)
        );
        Criteria staleReopened = new Criteria().andOperator(
            Criteria.where("status").is(ComplaintStatus.REOPENED), statusAgeCriteria(cutoff)
        );
        Query query = new Query(new Criteria().orOperator(staleOpen, staleReopened));
        Update update = new Update()
            .set("status", ComplaintStatus.INCOMPLETE)
            .set("updatedAt", now);
        return mongoTemplate.updateMulti(query, update, Complaint.class).getModifiedCount();
    }

    private Criteria statusAgeCriteria(Instant cutoff) {
        Criteria legacyStatusAge = new Criteria().andOperator(
            Criteria.where("statusSince").is(null),
            new Criteria().orOperator(
                Criteria.where("updatedAt").lt(cutoff),
                new Criteria().andOperator(
                    Criteria.where("updatedAt").is(null),
                    Criteria.where("createdAt").lt(cutoff)
                )
            )
        );
        return new Criteria().orOperator(
            Criteria.where("statusSince").lt(cutoff),
            legacyStatusAge
        );
    }
}
