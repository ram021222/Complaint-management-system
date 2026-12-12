package com.complaintmanagement.backend.config;

import com.complaintmanagement.backend.model.Feedback;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.aggregation.AggregationResults;
import org.springframework.data.mongodb.core.index.IndexOperations;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class FeedbackIndexConfigurationTest {
    private final MongoTemplate mongoTemplate = mock(MongoTemplate.class);
    private final IndexOperations indexOperations = mock(IndexOperations.class);
    private final FeedbackIndexConfiguration configuration = new FeedbackIndexConfiguration();

    @Test
    void createsUniqueIndexOnlyAfterDuplicatePreflightPasses() {
        when(mongoTemplate.aggregate(any(Aggregation.class), eq(Feedback.class), eq(Document.class)))
            .thenReturn(new AggregationResults<>(java.util.List.of(), new Document()));
        when(mongoTemplate.indexOps(Feedback.class)).thenReturn(indexOperations);

        configuration.ensureFeedbackComplaintUniqueIndex(mongoTemplate).afterSingletonsInstantiated();

        verify(indexOperations).ensureIndex(any());
    }

    @Test
    void refusesToCreateIndexWhenDuplicateFeedbackExists() {
        Document duplicateGroup = new Document("_id", "complaint-1").append("feedbackCount", 2);
        when(mongoTemplate.aggregate(any(Aggregation.class), eq(Feedback.class), eq(Document.class)))
            .thenReturn(new AggregationResults<>(java.util.List.of(duplicateGroup), new Document()));

        IllegalStateException error = assertThrows(IllegalStateException.class,
            () -> configuration.ensureFeedbackComplaintUniqueIndex(mongoTemplate).afterSingletonsInstantiated());

        assertTrue(error.getMessage().contains("found 1 duplicate complaintId group"));
        verify(mongoTemplate, never()).indexOps(Feedback.class);
    }
}
