package com.complaintmanagement.backend.config;

import com.complaintmanagement.backend.model.*;
import com.complaintmanagement.backend.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;
import java.time.LocalDateTime;

@Configuration
public class SupportAccountInitializer {
    @Bean
    CommandLineRunner createSupportAccount(UserRepository users, PasswordEncoder encoder,
        @Value("${SUPPORT_EMAIL:}") String email, @Value("${SUPPORT_PASSWORD:}") String password) {
        return args -> {
            if (email.isBlank() || password.isBlank()) return;
            String normalized = email.trim().toLowerCase();
            if (users.existsByEmail(normalized)) return;
            User support = new User();
            support.setName("Support"); support.setEmail(normalized);
            support.setPasswordHash(encoder.encode(password));
            support.setRole(UserRole.SUPPORT);
            support.setCreatedAt(LocalDateTime.now()); support.setUpdatedAt(LocalDateTime.now());
            users.save(support);
        };
    }
}
