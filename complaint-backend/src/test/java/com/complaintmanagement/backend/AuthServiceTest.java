package com.complaintmanagement.backend;

import com.complaintmanagement.backend.dto.RegisterRequest;
import com.complaintmanagement.backend.model.User;
import com.complaintmanagement.backend.model.UserRole;
import com.complaintmanagement.backend.repository.UserRepository;
import com.complaintmanagement.backend.security.JwtService;
import com.complaintmanagement.backend.service.AuthService;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;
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
        when(encoder.encode("password123")).thenReturn("hashed-password");
        when(users.save(any(User.class))).thenAnswer(invocation -> {
            User saved = invocation.getArgument(0);
            saved.setId("user-id");
            return saved;
        });
        when(jwtService.generateToken(any(User.class))).thenReturn("signed-token");

        Map<String, Object> response = service.register(
            new RegisterRequest("Person", "Person@Example.com", "password123"));

        assertEquals("signed-token", response.get("token"));
        assertEquals("USER", response.get("role"));
        assertEquals("person@example.com", response.get("email"));
        verify(users).save(argThat(user -> user.getRole() == UserRole.USER
            && "hashed-password".equals(user.getPasswordHash())));
    }

    @Test
    void concurrentDuplicateRegistrationReturnsConflict() {
        when(users.existsByEmail("person@example.com")).thenReturn(false);
        when(encoder.encode("password123")).thenReturn("hashed-password");
        when(users.save(any(User.class))).thenThrow(new org.springframework.dao.DuplicateKeyException("duplicate email"));

        org.springframework.web.server.ResponseStatusException error =
            assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> service.register(new RegisterRequest("Person", "Person@Example.com", "password123")));

        assertEquals(409, error.getStatusCode().value());
    }
}
