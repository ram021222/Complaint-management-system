package com.complaintmanagement.backend;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.scheduling.annotation.ScheduledAnnotationBeanPostProcessor;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest
class ComplaintBackendApplicationTests {
	@Autowired private ApplicationContext applicationContext;

	@DynamicPropertySource
	static void configureTestProperties(DynamicPropertyRegistry registry) {
		registry.add("app.jwt.secret", TestJwtSecret::value);
		registry.add("spring.mongodb.uri", () -> "mongodb://127.0.0.1:27017/complaint_management");
		registry.add("app.mongodb.feedback-unique-index-enabled", () -> false);
		registry.add("app.mongodb.user-email-unique-index-enabled", () -> false);
	}

	@Test
	void contextLoads() {
	}

	@Test
	void scheduledJobsAreDisabledInTestContexts() {
		assertTrue(applicationContext.getBeansOfType(ScheduledAnnotationBeanPostProcessor.class).isEmpty());
	}

}
