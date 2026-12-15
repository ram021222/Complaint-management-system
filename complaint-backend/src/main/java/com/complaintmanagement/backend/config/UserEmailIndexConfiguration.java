package com.complaintmanagement.backend.config;

import com.complaintmanagement.backend.model.User;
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
public class UserEmailIndexConfiguration {
    private static final String EMAIL_FIELD = "email";
    private static final String INDEX_NAME = "user_email_unique";

    @Bean
    @ConditionalOnProperty(name = "app.mongodb.user-email-unique-index-enabled", havingValue = "true", matchIfMissing = true)
    SmartInitializingSingleton ensureUserEmailUniqueIndex(MongoTemplate mongoTemplate) {
        return () -> {
            IndexOperations indexOperations = mongoTemplate.indexOps(User.class);
            List<IndexInfo> existingIndexes = indexOperations.getIndexInfo();

            if (existingIndexes.stream().anyMatch(UserEmailIndexConfiguration::isEquivalentIndex)) {
                return;
            }

            IndexInfo conflictingIndex = existingIndexes.stream()
                .filter(UserEmailIndexConfiguration::conflictsWithRequiredIndex)
                .findFirst()
                .orElse(null);
            if (conflictingIndex != null) {
                throw new IllegalStateException(
                    "Existing users index '" + conflictingIndex.getName()
                        + "' with keys " + conflictingIndex.getIndexFields()
                        + " and unique=" + conflictingIndex.isUnique()
                        + " conflicts with the required unique ascending index on email. "
                        + "Reconcile the index manually; no index or user records were changed.");
            }

            var duplicateGroups = mongoTemplate.aggregate(
                Aggregation.newAggregation(
                    Aggregation.group(EMAIL_FIELD).count().as("userCount"),
                    Aggregation.match(Criteria.where("userCount").gt(1))),
                User.class,
                Document.class
            ).getMappedResults();

            if (!duplicateGroups.isEmpty()) {
                throw new IllegalStateException(
                    "Cannot create the users email unique index: found "
                        + duplicateGroups.size()
                        + " duplicate email group(s). Reconcile existing user records before restarting; no records were changed.");
            }

            try {
                indexOperations.createIndex(
                    new Index()
                        .on(EMAIL_FIELD, Sort.Direction.ASC)
                        .unique()
                        .named(INDEX_NAME));
            } catch (DataIntegrityViolationException exception) {
                throw new IllegalStateException(
                    "Could not create the users email unique index. Check for concurrent duplicate email records.",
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
            && EMAIL_FIELD.equals(fields.get(0).getKey())
            && fields.get(0).getDirection() == Sort.Direction.ASC;
    }

    private static boolean conflictsWithRequiredIndex(IndexInfo index) {
        return INDEX_NAME.equals(index.getName())
            || index.getIndexFields().stream()
                .anyMatch(field -> EMAIL_FIELD.equals(field.getKey()));
    }
}
