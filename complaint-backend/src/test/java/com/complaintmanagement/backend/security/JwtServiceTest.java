package com.complaintmanagement.backend.security;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class JwtServiceTest {
    @Test
    void missingSecretFailsWithEnvironmentConfigurationMessage() {
        IllegalStateException error = assertThrows(IllegalStateException.class,
            () -> new JwtService(" ", 86_400_000));

        assertEquals(
            "JWT_SECRET is required. Set it in the backend process environment before starting the application.",
            error.getMessage());
    }
}
