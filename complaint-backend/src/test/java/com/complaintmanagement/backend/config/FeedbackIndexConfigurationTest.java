package com.complaintmanagement.backend.config;

import com.complaintmanagement.backend.model.Feedback;
import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.aggregation.AggregationResults;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.index.IndexField;
import org.springframework.data.mongodb.core.index.IndexInfo;
import org.springframework.data.mongodb.core.index.IndexOperations;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class FeedbackIndexConfigurationTest {
    private final MongoTemplate mongoTemplate = mock(MongoTemplate.class);
    private final IndexOperations indexOperations = mock(IndexOperations.class);
    private final FeedbackIndexConfiguration configuration = new FeedbackIndexConfiguration();

    @BeforeEach
    void setUp() {
        when(mongoTemplate.indexOps(Feedback.class)).thenReturn(indexOperations);
        when(indexOperations.getIndexInfo()).thenReturn(java.util.List.of());
    }

    @Test
    void createsUniqueIndexOnlyAfterDuplicatePreflightPasses() {
        when(mongoTemplate.aggregate(any(Aggregation.class), eq(Feedback.class), eq(Document.class)))
            .thenReturn(new AggregationResults<>(java.util.List.of(), new Document()));

        configuration.ensureFeedbackComplaintUniqueIndex(mongoTemplate).afterSingletonsInstantiated();

        verify(indexOperations).createIndex(any());
    }

    @Test
    void acceptsEquivalentUniqueIndexRegardlessOfItsName() {
        when(indexOperations.getIndexInfo()).thenReturn(java.util.List.of(
            indexInfo("uniq_feedback_complaint_id", true, "complaintId", Sort.Direction.ASC)));

        configuration.ensureFeedbackComplaintUniqueIndex(mongoTemplate).afterSingletonsInstantiated();

        verify(indexOperations, never()).createIndex(any());
        verify(mongoTemplate, never()).aggregate(any(Aggregation.class), eq(Feedback.class), eq(Document.class));
    }

    @Test
    void refusesToCreateIndexWhenDuplicateFeedbackExists() {
        Document duplicateGroup = new Document("_id", "complaint-1").append("feedbackCount", 2);
        when(mongoTemplate.aggregate(any(Aggregation.class), eq(Feedback.class), eq(Document.class)))
            .thenReturn(new AggregationResults<>(java.util.List.of(duplicateGroup), new Document()));

        IllegalStateException error = assertThrows(IllegalStateException.class,
            () -> configuration.ensureFeedbackComplaintUniqueIndex(mongoTemplate).afterSingletonsInstantiated());

        assertTrue(error.getMessage().contains("found 1 duplicate complaintId group"));
        verify(indexOperations, never()).createIndex(any());
    }

    @Test
    void reportsConflictWhenComplaintIdIndexIsNotUnique() {
        when(indexOperations.getIndexInfo()).thenReturn(java.util.List.of(
            indexInfo("feedback_complaint_id", false, "complaintId", Sort.Direction.ASC)));

        IllegalStateException error = assertThrows(IllegalStateException.class,
            () -> configuration.ensureFeedbackComplaintUniqueIndex(mongoTemplate).afterSingletonsInstantiated());

        assertTrue(error.getMessage().contains("feedback_complaint_id"));
        assertTrue(error.getMessage().contains("unique=false"));
        verify(indexOperations, never()).createIndex(any());
        verify(mongoTemplate, never()).aggregate(any(Aggregation.class), eq(Feedback.class), eq(Document.class));
    }

    @Test
    void reportsConflictWhenConfiguredIndexNameHasDifferentKeys() {
        when(indexOperations.getIndexInfo()).thenReturn(java.util.List.of(
            indexInfo(Feedback.COMPLAINT_ID_UNIQUE_INDEX, true, "userId", Sort.Direction.ASC)));

        IllegalStateException error = assertThrows(IllegalStateException.class,
            () -> configuration.ensureFeedbackComplaintUniqueIndex(mongoTemplate).afterSingletonsInstantiated());

        assertTrue(error.getMessage().contains(Feedback.COMPLAINT_ID_UNIQUE_INDEX));
        assertTrue(error.getMessage().contains("userId"));
        verify(indexOperations, never()).createIndex(any());
        verify(mongoTemplate, never()).aggregate(any(Aggregation.class), eq(Feedback.class), eq(Document.class));
    }

    private IndexInfo indexInfo(String name, boolean unique, String field, Sort.Direction direction) {
        return new IndexInfo(
            java.util.List.of(IndexField.create(field, direction)),
            name,
            unique,
            false,
            null);
    }
}
