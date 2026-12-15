package com.complaintmanagement.backend.config;

import org.springframework.beans.factory.BeanInitializationException;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

@Configuration(proxyBeanMethods = false)
public class MongoDatabaseConfiguration {
    @Bean
    static BeanFactoryPostProcessor validateMongoConfiguration(Environment environment) {
        return beanFactory -> {
            String databaseName = environment.getProperty("spring.mongodb.database");
            if (databaseName == null || databaseName.isBlank()) {
                throw new BeanInitializationException(
                    "MongoDB database name is required. Set spring.mongodb.database (expected: complaint_management).");
            }

            String mongoUri = environment.getProperty("spring.mongodb.uri");
            if (mongoUri == null || mongoUri.isBlank()) {
                throw new BeanInitializationException(
                    "MongoDB connection URI is required. Set MONGO_URI to the MongoDB Atlas connection URI.");
            }
            if (!mongoUri.startsWith("mongodb://") && !mongoUri.startsWith("mongodb+srv://")) {
                throw new BeanInitializationException(
                    "MONGO_URI must use the mongodb:// or mongodb+srv:// scheme.");
            }
        };
    }
}
