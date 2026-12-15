package com.complaintmanagement.backend.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.BeanInitializationException;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.mock.env.MockEnvironment;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MongoDatabaseConfigurationTest {
    private final MongoDatabaseConfiguration configuration = new MongoDatabaseConfiguration();
    private static final String TEST_MONGO_URI = "mongodb://127.0.0.1:27017/complaint_management";

    @Test
    void acceptsConfiguredDatabaseNameAndUri() {
        MockEnvironment environment = new MockEnvironment()
            .withProperty("spring.mongodb.database", "complaint_management")
            .withProperty("spring.mongodb.uri", TEST_MONGO_URI);

        assertDoesNotThrow(() -> configuration.validateMongoConfiguration(environment)
            .postProcessBeanFactory(new DefaultListableBeanFactory()));
    }

    @Test
    void reportsClearErrorWhenDatabaseNameIsMissing() {
        MockEnvironment environment = new MockEnvironment();

        BeanInitializationException error = assertThrows(BeanInitializationException.class,
            () -> configuration.validateMongoConfiguration(environment)
                .postProcessBeanFactory(new DefaultListableBeanFactory()));

        assertEquals(
            "MongoDB database name is required. Set spring.mongodb.database (expected: complaint_management).",
            error.getMessage());
    }

    @Test
    void rejectsBlankDatabaseName() {
        MockEnvironment environment = new MockEnvironment()
            .withProperty("spring.mongodb.database", " ");

        assertThrows(BeanInitializationException.class,
            () -> configuration.validateMongoConfiguration(environment)
                .postProcessBeanFactory(new DefaultListableBeanFactory()));
    }

    @Test
    void reportsClearErrorWhenMongoUriIsMissing() {
        MockEnvironment environment = new MockEnvironment()
            .withProperty("spring.mongodb.database", "complaint_management");

        BeanInitializationException error = assertThrows(BeanInitializationException.class,
            () -> configuration.validateMongoConfiguration(environment)
                .postProcessBeanFactory(new DefaultListableBeanFactory()));

        assertEquals(
            "MongoDB connection URI is required. Set MONGO_URI to the MongoDB Atlas connection URI.",
            error.getMessage());
    }

    @Test
    void rejectsUnsupportedMongoUriScheme() {
        MockEnvironment environment = new MockEnvironment()
            .withProperty("spring.mongodb.database", "complaint_management")
            .withProperty("spring.mongodb.uri", "http://example.test");

        BeanInitializationException error = assertThrows(BeanInitializationException.class,
            () -> configuration.validateMongoConfiguration(environment)
                .postProcessBeanFactory(new DefaultListableBeanFactory()));

        assertEquals("MONGO_URI must use the mongodb:// or mongodb+srv:// scheme.", error.getMessage());
    }
}
