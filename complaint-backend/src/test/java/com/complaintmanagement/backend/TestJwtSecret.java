package com.complaintmanagement.backend;

import java.security.SecureRandom;
import java.util.Base64;

final class TestJwtSecret {
    private static final String VALUE = generate();

    private TestJwtSecret() {}

    static String value() {
        return VALUE;
    }

    private static String generate() {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        return Base64.getEncoder().encodeToString(key);
    }
}
