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
import org.springframework.data.mongodb.core.index.IndexField;
import org.springframework.data.mongodb.core.index.IndexInfo;
import org.springframework.data.mongodb.core.index.IndexOperations;
import org.springframework.data.mongodb.core.query.Criteria;
import java.util.List;

@Configuration
public class FeedbackIndexConfiguration {
    private static final String COMPLAINT_ID_FIELD = "complaintId";

    @Bean
    @ConditionalOnProperty(name = "app.mongodb.feedback-unique-index-enabled", havingValue = "true", matchIfMissing = true)
    SmartInitializingSingleton ensureFeedbackComplaintUniqueIndex(MongoTemplate mongoTemplate) {
        return () -> {
            IndexOperations indexOperations = mongoTemplate.indexOps(Feedback.class);
            List<IndexInfo> existingIndexes = indexOperations.getIndexInfo();

            if (existingIndexes.stream().anyMatch(FeedbackIndexConfiguration::isEquivalentIndex)) {
                return;
            }

            IndexInfo conflictingIndex = existingIndexes.stream()
                .filter(index -> FeedbackIndexConfiguration.conflictsWithRequiredIndex(index))
                .findFirst()
                .orElse(null);
            if (conflictingIndex != null) {
                throw new IllegalStateException(
                    "Existing feedback index '" + conflictingIndex.getName()
                        + "' with keys " + conflictingIndex.getIndexFields()
                        + " and unique=" + conflictingIndex.isUnique()
                        + " conflicts with the required unique ascending index on complaintId. "
                        + "Reconcile the index manually; no index or feedback records were changed.");
            }

            var duplicateGroups = mongoTemplate.aggregate(
                Aggregation.newAggregation(
                    Aggregation.group(COMPLAINT_ID_FIELD).count().as("feedbackCount"),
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
                indexOperations.createIndex(
                    new Index()
                        .on(COMPLAINT_ID_FIELD, Sort.Direction.ASC)
                        .unique()
                        .named(Feedback.COMPLAINT_ID_UNIQUE_INDEX));
            } catch (DataIntegrityViolationException exception) {
                throw new IllegalStateException(
                    "Could not create the feedback complaint unique index. Check for concurrent duplicate feedback records.",
                    exception);
            }
        };
    }

    private static boolean isEquivalentIndex(IndexInfo index) {
        List<IndexField> fields = index.getIndexFields();
        return index.isUnique()
            && !index.isSparse()
            && index.getPartialFilterExpression() == null
            && fields.size() == 1
            && COMPLAINT_ID_FIELD.equals(fields.get(0).getKey())
            && fields.get(0).getDirection() == Sort.Direction.ASC;
    }

    private static boolean conflictsWithRequiredIndex(IndexInfo index) {
        return Feedback.COMPLAINT_ID_UNIQUE_INDEX.equals(index.getName())
            || index.getIndexFields().stream()
                .anyMatch(field -> COMPLAINT_ID_FIELD.equals(field.getKey()));
    }
}
