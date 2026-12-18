package com.complaintmanagement.backend;

import com.complaintmanagement.backend.model.Complaint;
import com.complaintmanagement.backend.model.ComplaintStatus;
import com.complaintmanagement.backend.model.Feedback;
import com.complaintmanagement.backend.model.User;
import com.complaintmanagement.backend.model.UserRole;
import com.complaintmanagement.backend.repository.ComplaintRepository;
import com.complaintmanagement.backend.repository.FeedbackRepository;
import com.complaintmanagement.backend.repository.UserRepository;
import com.complaintmanagement.backend.repository.SupportNotificationRepository;
import com.complaintmanagement.backend.security.JwtService;
import com.complaintmanagement.backend.service.SupportNotificationService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class ComplaintApiIntegrationTest {
    private static final String FRONTEND_ORIGIN = "http://localhost:5173";

    @Autowired private WebApplicationContext context;
    @Autowired private JwtService jwtService;
    @MockitoBean private UserRepository users;
    @MockitoBean private ComplaintRepository complaints;
    @MockitoBean private FeedbackRepository feedbacks;
    @MockitoBean private SupportNotificationRepository supportNotifications;
    @MockitoBean private SupportNotificationService supportNotificationService;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final Map<String, User> usersByEmail = new HashMap<>();
    private final Map<String, Complaint> complaintsById = new HashMap<>();
    private final Map<String, Feedback> feedbackByComplaintId = new HashMap<>();
    private MockMvc mockMvc;

    @DynamicPropertySource
    static void configureTestProperties(DynamicPropertyRegistry registry) {
        registry.add("app.jwt.secret", TestJwtSecret::value);
        registry.add("spring.mongodb.uri", () -> "mongodb://127.0.0.1:27017/complaint_management");
        registry.add("app.mongodb.feedback-unique-index-enabled", () -> false);
        registry.add("app.mongodb.user-email-unique-index-enabled", () -> false);
    }

    @BeforeEach
    void setUp() {
        usersByEmail.clear();
        complaintsById.clear();
        feedbackByComplaintId.clear();

        when(users.existsByEmail(anyString())).thenAnswer(invocation ->
            usersByEmail.containsKey(invocation.getArgument(0)));
        when(users.findByEmail(anyString())).thenAnswer(invocation ->
            Optional.ofNullable(usersByEmail.get(invocation.getArgument(0))));
        doAnswer(invocation -> {
            User user = invocation.getArgument(0);
            if (user.getId() == null) {
                user.setId(UUID.randomUUID().toString());
            }
            usersByEmail.put(user.getEmail(), user);
            return user;
        }).when(users).save(any(User.class));

        when(complaints.findById(anyString())).thenAnswer(invocation ->
            Optional.ofNullable(complaintsById.get(invocation.getArgument(0))));
        when(complaints.findByUserIdOrderByCreatedAtDesc(anyString())).thenAnswer(invocation -> {
            String userId = invocation.getArgument(0);
            return complaintsById.values().stream()
                .filter(complaint -> userId.equals(complaint.getUserId()))
                .sorted(Comparator.comparing(
                    Complaint::getCreatedAt,
                    Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
        });
        when(complaints.findAll()).thenAnswer(invocation -> new ArrayList<>(complaintsById.values()));
        doAnswer(invocation -> {
            Complaint complaint = invocation.getArgument(0);
            if (complaint.getId() == null) {
                complaint.setId(UUID.randomUUID().toString());
            }
            complaintsById.put(complaint.getId(), complaint);
            return complaint;
        }).when(complaints).save(any(Complaint.class));

        when(feedbacks.findByComplaintId(anyString())).thenAnswer(invocation ->
            Optional.ofNullable(feedbackByComplaintId.get(invocation.getArgument(0))));
        doAnswer(invocation -> {
            Feedback feedback = invocation.getArgument(0);
            if (feedback.getId() == null) {
                feedback.setId(UUID.randomUUID().toString());
            }
            feedbackByComplaintId.put(feedback.getComplaintId(), feedback);
            return feedback;
        }).when(feedbacks).save(any(Feedback.class));

        mockMvc = MockMvcBuilders.webAppContextSetup(context)
            .addFilters(context.getBean(FilterChainProxy.class))
            .build();
    }

    @Test
    void registrationLoginAndAuthenticatedComplaintReadbackWorkThroughHttp() throws Exception {
        String email = newEmail();
        String password = newPassword();
        String token = registerUser(email, password);

        mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("email", email, "password", password))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.role").value("USER"))
            .andExpect(jsonPath("$.email").value(email));

        MvcResult created = mockMvc.perform(post("/api/complaints")
                .header(HttpHeaders.AUTHORIZATION, bearer(token))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of(
                    "title", "Test complaint",
                    "description", "A test description",
                    "category", "Testing"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("OPEN"))
            .andExpect(jsonPath("$.userEmail").value(email))
            .andReturn();
        JsonNode createdBody = read(created);
        String complaintId = createdBody.path("id").asText();
        String createdAt = createdBody.path("createdAt").asText();
        assertFalse(complaintId.isBlank());
        assertTrue(createdAt.endsWith("Z"));
        Instant.parse(createdAt);
        assertEquals(createdAt, createdBody.path("updatedAt").asText());

        MvcResult list = mockMvc.perform(get("/api/complaints/my")
                .header(HttpHeaders.AUTHORIZATION, bearer(token)))
            .andExpect(status().isOk())
            .andReturn();
        assertEquals(1, read(list).size());

        mockMvc.perform(get("/api/complaints/{id}", complaintId)
                .header(HttpHeaders.AUTHORIZATION, bearer(token)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(complaintId));
    }

    @Test
    void registrationAndLoginRejectInvalidInputsAndDuplicateAccounts() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
            .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("name", "Invalid", "email", "not-an-email", "password", newPassword()))))
            .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("name", "Weak", "email", newEmail(), "password", "Password123"))))
            .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
            .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("email", "not-an-email", "password", newPassword()))))
            .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("email", "person@example.test", "password", "x".repeat(73)))))
            .andExpect(status().isBadRequest());

        String email = newEmail();
        String password = newPassword();
        registerUser(email, password);

        mockMvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("name", "Duplicate", "email", email, "password", password))))
            .andExpect(status().isConflict());

        mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("email", email, "password", newPassword()))))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsMissingInvalidAndExpiredJwtForEveryProtectedRoute() throws Exception {
        String complaintBody = json(Map.of(
            "title", "Test", "description", "Test body", "category", "Test"));
        String statusBody = json(Map.of("status", "IN_PROGRESS"));
        String feedbackBody = json(Map.of("rating", 5, "comment", "Test"));

        List<MockHttpServletRequestBuilder> protectedRequests = List.of(
            post("/api/complaints").contentType(MediaType.APPLICATION_JSON).content(complaintBody),
            get("/api/complaints/my"),
            get("/api/complaints/{id}", "test-id"),
            put("/api/complaints/{id}/reopen", "test-id"),
            get("/api/complaints"),
            put("/api/complaints/{id}/status", "test-id")
                .contentType(MediaType.APPLICATION_JSON).content(statusBody),
            post("/api/feedback/{complaintId}", "test-id")
                .contentType(MediaType.APPLICATION_JSON).content(feedbackBody));
        for (MockHttpServletRequestBuilder request : protectedRequests) {
            mockMvc.perform(request).andExpect(status().isUnauthorized());
        }

        mockMvc.perform(get("/api/complaints/my")
                .header(HttpHeaders.AUTHORIZATION, bearer("not-a-jwt")))
            .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/complaints/my")
                .header(HttpHeaders.AUTHORIZATION, bearer(expiredUserToken())))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void complaintOwnershipAndNotFoundResponsesAreEnforced() throws Exception {
        String ownerToken = registerUser(newEmail(), newPassword());
        String otherUserToken = registerUser(newEmail(), newPassword());
        MvcResult created = createComplaint(ownerToken);
        String complaintId = read(created).path("id").asText();

        mockMvc.perform(get("/api/complaints/{id}", complaintId)
                .header(HttpHeaders.AUTHORIZATION, bearer(otherUserToken)))
            .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/complaints/{id}", UUID.randomUUID())
                .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken)))
            .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/complaints/my")
                .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken)))
            .andExpect(status().isOk())
            .andReturn();
    }

    @Test
    void supportCanUpdateStatusesAndOwnerCanReopenResolvedOrClosedComplaints() throws Exception {
        String ownerToken = registerUser(newEmail(), newPassword());
        String supportToken = supportToken();
        MvcResult created = createComplaint(ownerToken);
        String complaintId = read(created).path("id").asText();

        mockMvc.perform(get("/api/complaints")
                .header(HttpHeaders.AUTHORIZATION, bearer(supportToken)))
            .andExpect(status().isOk());

        mockMvc.perform(get("/api/complaints")
                .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken)))
            .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/complaints/{id}/status", complaintId)
                .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("status", "IN_PROGRESS", "supportNote", "Assigned"))))
            .andExpect(status().isForbidden());

        MvcResult inProgress = mockMvc.perform(put("/api/complaints/{id}/status", complaintId)
                .header(HttpHeaders.AUTHORIZATION, bearer(supportToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("status", "IN_PROGRESS", "supportNote", "Assigned"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("IN_PROGRESS"))
            .andReturn();
        assertTrue(read(inProgress).path("updatedAt").asText().endsWith("Z"));

        MvcResult closed = mockMvc.perform(put("/api/complaints/{id}/status", complaintId)
                .header(HttpHeaders.AUTHORIZATION, bearer(supportToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("status", "CLOSED", "supportNote", "Resolved"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("CLOSED"))
            .andReturn();
        JsonNode closedBody = read(closed);
        String closedAt = closedBody.path("closedAt").asText();
        assertTrue(closedBody.path("updatedAt").asText().endsWith("Z"));
        assertTrue(closedAt.endsWith("Z"));
        Instant.parse(closedAt);
        assertEquals(closedAt, closedBody.path("updatedAt").asText());
        assertNotNull(complaintsById.get(complaintId).getClosedAt());

        MvcResult reopened = mockMvc.perform(put("/api/complaints/{id}/reopen", complaintId)
                .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("REOPENED"))
            .andReturn();
        JsonNode reopenedBody = read(reopened);
        assertTrue(reopenedBody.path("updatedAt").asText().endsWith("Z"));
        assertTrue(reopenedBody.path("closedAt").isNull());
        assertEquals(ComplaintStatus.REOPENED, complaintsById.get(complaintId).getStatus());
        assertNull(complaintsById.get(complaintId).getClosedAt());

        mockMvc.perform(put("/api/complaints/{id}/reopen", complaintId)
                .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken)))
            .andExpect(status().isBadRequest());

        MvcResult resolved = createComplaint(ownerToken);
        String resolvedId = read(resolved).path("id").asText();
        mockMvc.perform(put("/api/complaints/{id}/status", resolvedId)
                .header(HttpHeaders.AUTHORIZATION, bearer(supportToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("status", "RESOLVED"))))
            .andExpect(status().isOk());
        mockMvc.perform(put("/api/complaints/{id}/reopen", resolvedId)
                .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("REOPENED"));
    }


    @Test
    void complaintAndFeedbackValidationAndFeedbackUniquenessAreEnforced() throws Exception {
        String ownerEmail = newEmail();
        String ownerToken = registerUser(ownerEmail, newPassword());
        User owner = usersByEmail.get(ownerEmail);
        Complaint closedComplaint = new Complaint();
        closedComplaint.setId(UUID.randomUUID().toString());
        closedComplaint.setUserId(owner.getId());
        closedComplaint.setUserEmail(ownerEmail);
        closedComplaint.setStatus(ComplaintStatus.CLOSED);
        complaintsById.put(closedComplaint.getId(), closedComplaint);

        mockMvc.perform(post("/api/complaints")
                .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
            .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/feedback/{complaintId}", closedComplaint.getId())
                .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("rating", 6, "comment", "Out of range"))))
            .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/feedback/{complaintId}", closedComplaint.getId())
                .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("rating", 5, "comment", " "))))
            .andExpect(status().isBadRequest());

        String feedbackBody = json(Map.of("rating", 5, "comment", "Satisfied"));
        mockMvc.perform(post("/api/feedback/{complaintId}", closedComplaint.getId())
                .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content(feedbackBody))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.rating").value(5));

        mockMvc.perform(post("/api/feedback/{complaintId}", closedComplaint.getId())
                .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content(feedbackBody))
            .andExpect(status().isConflict());
        assertTrue(feedbackByComplaintId.containsKey(closedComplaint.getId()));

        mockMvc.perform(post("/api/feedback/{complaintId}", closedComplaint.getId())
                .header(HttpHeaders.AUTHORIZATION, bearer(supportToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(feedbackBody))
            .andExpect(status().isForbidden());
    }

    @Test
    void corsPreflightAllowsConfiguredOriginMethodsAndHeadersWithoutCredentials() throws Exception {
        MvcResult result = mockMvc.perform(options("/api/complaints/my")
                .header(HttpHeaders.ORIGIN, FRONTEND_ORIGIN)
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "Authorization,Content-Type"))
            .andExpect(status().isOk())
            .andReturn();

        assertEquals(FRONTEND_ORIGIN, result.getResponse().getHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
        String allowedMethods = result.getResponse().getHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_METHODS);
        for (String method : List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")) {
            assertTrue(allowedMethods.contains(method));
        }
        String allowedHeaders = result.getResponse().getHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_HEADERS);
        assertTrue(allowedHeaders.contains("Authorization"));
        assertTrue(allowedHeaders.contains("Content-Type"));
        assertEquals(null, result.getResponse().getHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS));
    }

    private MvcResult createComplaint(String token) throws Exception {
        return mockMvc.perform(post("/api/complaints")
                .header(HttpHeaders.AUTHORIZATION, bearer(token))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of(
                    "title", "Workflow complaint",
                    "description", "Created for API verification",
                    "category", "Testing"))))
            .andExpect(status().isOk())
            .andReturn();
    }

    private String registerUser(String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("name", "API User", "email", email, "password", password))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.role").value("USER"))
            .andReturn();
        return read(result).path("token").asText();
    }

    private String supportToken() {
        User support = new User();
        support.setId(UUID.randomUUID().toString());
        support.setName("API Support");
        support.setEmail(newEmail());
        support.setRole(UserRole.SUPPORT);
        usersByEmail.put(support.getEmail(), support);
        return jwtService.generateToken(support);
    }

    private String expiredUserToken() {
        Instant now = Instant.now();
        return Jwts.builder()
            .subject(newEmail())
            .claim("role", UserRole.USER.name())
            .issuedAt(Date.from(now.minusSeconds(30)))
            .expiration(Date.from(now.minusSeconds(1)))
            .signWith(Keys.hmacShaKeyFor(Decoders.BASE64.decode(TestJwtSecret.value())))
            .compact();
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }

    private JsonNode read(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private String newEmail() {
        return UUID.randomUUID() + "@example.test";
    }

    private String newPassword() {
        return UUID.randomUUID().toString();
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }
}
