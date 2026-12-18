package com.complaintmanagement.backend;

import com.complaintmanagement.backend.dto.RegisterRequest;
import com.complaintmanagement.backend.model.User;
import com.complaintmanagement.backend.model.UserRole;
import com.complaintmanagement.backend.repository.UserRepository;
import com.complaintmanagement.backend.security.JwtService;
import com.complaintmanagement.backend.service.AuthService;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AuthServiceTest {
    private final UserRepository users = mock(UserRepository.class);
    private final PasswordEncoder encoder = mock(PasswordEncoder.class);
    private final JwtService jwtService = mock(JwtService.class);
    private final AuthService service = new AuthService(users, encoder, jwtService);

    @Test
    void registrationAlwaysCreatesUserRoleAndReturnsJwtSession() {
        when(users.existsByEmail("person@example.com")).thenReturn(false);
        when(encoder.encode("Strong!123")).thenReturn("hashed-password");
        when(users.save(any(User.class))).thenAnswer(invocation -> {
            User saved = invocation.getArgument(0);
            saved.setId("user-id");
            return saved;
        });
        when(jwtService.generateToken(any(User.class))).thenReturn("signed-token");

        Map<String, Object> response = service.register(
            new RegisterRequest("Person", "Person@Example.com", "Strong!123"));

        assertEquals("signed-token", response.get("token"));
        assertEquals("USER", response.get("role"));
        assertEquals("person@example.com", response.get("email"));
        verify(users).save(argThat(user -> user.getRole() == UserRole.USER
            && "hashed-password".equals(user.getPasswordHash())));
    }

    @Test
    void concurrentDuplicateRegistrationReturnsConflict() {
        when(users.existsByEmail("person@example.com")).thenReturn(false);
        when(encoder.encode("Strong!123")).thenReturn("hashed-password");
        when(users.save(any(User.class))).thenThrow(new org.springframework.dao.DuplicateKeyException("duplicate email"));

        org.springframework.web.server.ResponseStatusException error =
            assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> service.register(new RegisterRequest("Person", "Person@Example.com", "Strong!123")));

        assertEquals(409, error.getStatusCode().value());
    }

    @Test
    void registrationRejectsPasswordsBeyondBcryptUtf8Limit() {
        String password = "Aa1!" + "é".repeat(35);
        org.springframework.web.server.ResponseStatusException error =
            assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> service.register(new RegisterRequest("Person", "person@example.com", password)));
        assertEquals(400, error.getStatusCode().value());
        verifyNoInteractions(encoder);
    }

    @Test
    void loginRejectsPasswordsBeyondBcryptUtf8LimitWithGenericError() {
        String password = "Aa1!" + "é".repeat(35);
        org.springframework.web.server.ResponseStatusException error =
            assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> service.login(new com.complaintmanagement.backend.dto.LoginRequest(
                    "person@example.com", password)));

        assertEquals(401, error.getStatusCode().value());
        assertEquals("Invalid email or password", error.getReason());
        verifyNoInteractions(users, encoder);
    }

    @Test
    void bcryptPreservesPasswordCompatibilityAtAndBelowTheUtf8ByteLimit() {
        String belowLimit = "Aa1!" + "é".repeat(33) + "x";
        String password = "Aa1!" + "é".repeat(34);
        String aboveLimit = password + "x";
        assertEquals(71, belowLimit.getBytes(java.nio.charset.StandardCharsets.UTF_8).length);
        assertEquals(72, password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length);
        assertEquals(73, aboveLimit.getBytes(java.nio.charset.StandardCharsets.UTF_8).length);

        BCryptPasswordEncoder bcrypt = new BCryptPasswordEncoder();
        String belowLimitHash = bcrypt.encode(belowLimit);
        String hash = bcrypt.encode(password);

        assertTrue(bcrypt.matches(belowLimit, belowLimitHash));
        assertTrue(bcrypt.matches(password, hash));
        assertThrows(IllegalArgumentException.class, () -> bcrypt.encode(aboveLimit));
    }

    @Test
    void unknownEmailAndWrongPasswordUseTheSameGenericLoginError() {
        when(users.findByEmail("missing@example.com")).thenReturn(java.util.Optional.empty());
        when(users.findByEmail("person@example.com")).thenReturn(java.util.Optional.of(user()));
        when(encoder.matches("wrong", "stored-hash")).thenReturn(false);
        var unknownEmail = assertThrows(org.springframework.web.server.ResponseStatusException.class,
            () -> service.login(new com.complaintmanagement.backend.dto.LoginRequest("missing@example.com", "wrong")));
        var wrongPassword = assertThrows(org.springframework.web.server.ResponseStatusException.class,
            () -> service.login(new com.complaintmanagement.backend.dto.LoginRequest("person@example.com", "wrong")));
        assertEquals(unknownEmail.getReason(), wrongPassword.getReason());
        assertEquals(401, unknownEmail.getStatusCode().value());
    }

    private User user() {
        User user = new User();
        user.setEmail("person@example.com");
        user.setRole(UserRole.USER);
        user.setPasswordHash("stored-hash");
        user.setId("user-id");
        return user;
    }
}
