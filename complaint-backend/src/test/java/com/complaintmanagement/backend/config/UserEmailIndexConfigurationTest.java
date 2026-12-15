package com.complaintmanagement.backend.config;

import com.complaintmanagement.backend.model.User;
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

class UserEmailIndexConfigurationTest {
    private final MongoTemplate mongoTemplate = mock(MongoTemplate.class);
    private final IndexOperations indexOperations = mock(IndexOperations.class);
    private final UserEmailIndexConfiguration configuration = new UserEmailIndexConfiguration();

    @BeforeEach
    void setUp() {
        when(mongoTemplate.indexOps(User.class)).thenReturn(indexOperations);
        when(indexOperations.getIndexInfo()).thenReturn(java.util.List.of());
        when(mongoTemplate.aggregate(any(Aggregation.class), eq(User.class), eq(Document.class)))
            .thenReturn(new AggregationResults<>(java.util.List.of(), new Document()));
    }

    @Test
    void createsUniqueEmailIndexAfterDuplicatePreflightPasses() {
        configuration.ensureUserEmailUniqueIndex(mongoTemplate).afterSingletonsInstantiated();

        verify(indexOperations).createIndex(any());
    }

    @Test
    void acceptsEquivalentUniqueIndexRegardlessOfItsName() {
        when(indexOperations.getIndexInfo()).thenReturn(java.util.List.of(
            indexInfo("user_email_1", true)));

        configuration.ensureUserEmailUniqueIndex(mongoTemplate).afterSingletonsInstantiated();

        verify(indexOperations, never()).createIndex(any());
        verify(mongoTemplate, never()).aggregate(any(Aggregation.class), eq(User.class), eq(Document.class));
    }

    @Test
    void reportsConflictingNonUniqueEmailIndex() {
        when(indexOperations.getIndexInfo()).thenReturn(java.util.List.of(
            indexInfo("email_1", false)));

        IllegalStateException error = assertThrows(IllegalStateException.class,
            () -> configuration.ensureUserEmailUniqueIndex(mongoTemplate).afterSingletonsInstantiated());

        assertTrue(error.getMessage().contains("email_1"));
        assertTrue(error.getMessage().contains("unique=false"));
        verify(indexOperations, never()).createIndex(any());
    }

    @Test
    void refusesToCreateIndexWhenDuplicateEmailsExist() {
        Document duplicateGroup = new Document("_id", "duplicate@example.test").append("userCount", 2);
        when(mongoTemplate.aggregate(any(Aggregation.class), eq(User.class), eq(Document.class)))
            .thenReturn(new AggregationResults<>(java.util.List.of(duplicateGroup), new Document()));

        IllegalStateException error = assertThrows(IllegalStateException.class,
            () -> configuration.ensureUserEmailUniqueIndex(mongoTemplate).afterSingletonsInstantiated());

        assertTrue(error.getMessage().contains("found 1 duplicate email group"));
        verify(indexOperations, never()).createIndex(any());
    }

    private IndexInfo indexInfo(String name, boolean unique) {
        return new IndexInfo(
            java.util.List.of(IndexField.create("email", Sort.Direction.ASC)),
            name,
            unique,
            false,
            null);
    }
}
