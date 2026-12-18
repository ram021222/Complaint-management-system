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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.hamcrest.Matchers.containsString;

@SpringBootTest
class SecurityAuthorizationTest {
    @Autowired private WebApplicationContext context;
    @Autowired private JwtService jwtService;
    private MockMvc mockMvc;

    @DynamicPropertySource
    static void configureJwtSecret(DynamicPropertyRegistry registry) {
        registry.add("app.jwt.secret", TestJwtSecret::value);
        registry.add("spring.mongodb.uri", () -> "mongodb://127.0.0.1:27017/complaint_management");
        registry.add("app.mongodb.feedback-unique-index-enabled", () -> false);
        registry.add("app.mongodb.user-email-unique-index-enabled", () -> false);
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
    void closedHistoryAndSupportNotificationsRequireSupportRole() throws Exception {
        mockMvc.perform(get("/api/complaints/history/closed"))
            .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/support/notifications"))
            .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/complaints/history/closed")
                .header(HttpHeaders.AUTHORIZATION, bearerToken(UserRole.USER)))
            .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/support/notifications/unread-count")
                .header(HttpHeaders.AUTHORIZATION, bearerToken(UserRole.USER)))
            .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/complaints/support/active")
                .header(HttpHeaders.AUTHORIZATION, bearerToken(UserRole.USER)))
            .andExpect(status().isForbidden());
    }

    @Test
    void corsAllowsConfiguredLocalFrontendOrigin() throws Exception {
        mockMvc.perform(options("/api/complaints/my")
                .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "Authorization,Content-Type"))
            .andExpect(status().isOk())
            .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:5173"))
            .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_METHODS, containsString("PATCH")))
            .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_HEADERS, containsString("Authorization")))
            .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS));
    }

    @Test
    void swaggerUiAndOpenApiDocumentArePublicAndDescribeJwtSecurity() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("/api/auth/register")))
            .andExpect(content().string(containsString("/api/auth/login")))
            .andExpect(content().string(containsString("/api/complaints")))
            .andExpect(content().string(containsString("/api/complaints/my")))
            .andExpect(content().string(containsString("/api/complaints/{id}")))
            .andExpect(content().string(containsString("/api/complaints/{id}/reopen")))
            .andExpect(content().string(containsString("/api/complaints/{id}/status")))
            .andExpect(content().string(containsString("/api/feedback/{complaintId}")))
            .andExpect(content().string(containsString("bearerAuth")));

        mockMvc.perform(get("/swagger-ui/index.html"))
            .andExpect(status().isOk());

        mockMvc.perform(get("/swagger-ui.html"))
            .andExpect(status().is3xxRedirection());
    }

    private String bearerToken(UserRole role) {
        User user = new User();
        user.setEmail(role.name().toLowerCase() + "@example.com");
        user.setRole(role);
        return "Bearer " + jwtService.generateToken(user);
    }
}
