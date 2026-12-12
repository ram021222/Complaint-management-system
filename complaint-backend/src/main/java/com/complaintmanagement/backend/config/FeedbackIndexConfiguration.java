package com.complaintmanagement.backend.config;

import com.complaintmanagement.backend.model.Feedback;
import org.bson.Document;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.query.Criteria;

@Configuration
public class FeedbackIndexConfiguration {
    @Bean
    @ConditionalOnProperty(name = "app.mongodb.feedback-unique-index-enabled", havingValue = "true", matchIfMissing = true)
    SmartInitializingSingleton ensureFeedbackComplaintUniqueIndex(MongoTemplate mongoTemplate) {
        return () -> {
            var duplicateGroups = mongoTemplate.aggregate(
                Aggregation.newAggregation(
                    Aggregation.group("complaintId").count().as("feedbackCount"),
                    Aggregation.match(Criteria.where("feedbackCount").gt(1))),
                Feedback.class,
                Document.class
            ).getMappedResults();

            if (!duplicateGroups.isEmpty()) {
                throw new IllegalStateException(
                    "Cannot create the feedback complaint unique index: found "
                        + duplicateGroups.size()
                        + " duplicate complaintId group(s). Reconcile existing feedback records before restarting; no records were changed.");
            }

            try {
                mongoTemplate.indexOps(Feedback.class).ensureIndex(
                    new Index()
                        .on("complaintId", Sort.Direction.ASC)
                        .unique()
                        .named(Feedback.COMPLAINT_ID_UNIQUE_INDEX));
            } catch (DataIntegrityViolationException exception) {
                throw new IllegalStateException(
                    "Could not create the feedback complaint unique index. Check for concurrent duplicate feedback records.",
                    exception);
            }
        };
    }
}
