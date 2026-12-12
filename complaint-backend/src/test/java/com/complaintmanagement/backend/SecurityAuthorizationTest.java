package com.complaintmanagement.backend;

import com.complaintmanagement.backend.model.User;
import com.complaintmanagement.backend.model.UserRole;
import com.complaintmanagement.backend.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class SecurityAuthorizationTest {
    @Autowired private WebApplicationContext context;
    @Autowired private JwtService jwtService;
    private MockMvc mockMvc;

    @DynamicPropertySource
    static void configureJwtSecret(DynamicPropertyRegistry registry) {
        registry.add("app.jwt.secret", TestJwtSecret::value);
        registry.add("app.mongodb.feedback-unique-index-enabled", () -> false);
    }

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
            .addFilters(context.getBean(FilterChainProxy.class))
            .build();
    }

    @Test
    void protectedComplaintEndpointsRequireAuthentication() throws Exception {
        mockMvc.perform(get("/api/complaints/my"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void protectedComplaintEndpointsRejectInvalidJwt() throws Exception {
        mockMvc.perform(get("/api/complaints/my")
                .header(HttpHeaders.AUTHORIZATION, "Bearer invalid-token"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void userCannotListAllComplaints() throws Exception {
        mockMvc.perform(get("/api/complaints")
                .header(HttpHeaders.AUTHORIZATION, bearerToken(UserRole.USER)))
            .andExpect(status().isForbidden());
    }

    @Test
    void supportCannotUseUserOnlyComplaintList() throws Exception {
        mockMvc.perform(get("/api/complaints/my")
                .header(HttpHeaders.AUTHORIZATION, bearerToken(UserRole.SUPPORT)))
            .andExpect(status().isForbidden());
    }

    @Test
    void corsAllowsConfiguredLocalFrontendOrigin() throws Exception {
        mockMvc.perform(options("/api/complaints/my")
                .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
            .andExpect(status().isOk())
            .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:5173"));
    }

    private String bearerToken(UserRole role) {
        User user = new User();
        user.setEmail(role.name().toLowerCase() + "@example.com");
        user.setRole(role);
        return "Bearer " + jwtService.generateToken(user);
    }
}
