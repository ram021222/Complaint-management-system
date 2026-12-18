package com.complaintmanagement.backend.service;

import com.complaintmanagement.backend.dto.*;
import com.complaintmanagement.backend.model.*;
import com.complaintmanagement.backend.repository.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.domain.Sort;
import org.bson.Document;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

@Service
public class ComplaintService {
    private final ComplaintRepository complaints;
    private final UserRepository users;
    private final MongoTemplate mongoTemplate;
    private final SupportNotificationService notifications;

    private static final Set<String> STANDARD_CATEGORIES = Set.of(
        "Internet / Wi-Fi", "Electricity", "Water Supply", "Hostel / Accommodation",
        "Food / Canteen", "Classroom / Infrastructure", "Transport", "Fees / Accounts",
        "Academic / Faculty", "Maintenance", "Security", "Other"
    );
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Kolkata");

    @Autowired
    public ComplaintService(ComplaintRepository complaints, UserRepository users, MongoTemplate mongoTemplate,
                            SupportNotificationService notifications) {
        this.complaints = complaints;
        this.users = users;
        this.mongoTemplate = mongoTemplate;
        this.notifications = notifications;
    }

    public Complaint create(String email, CreateComplaintRequest req) {
        User user = user(email);
        Complaint c = new Complaint();
        c.setTitle(req.title()); c.setDescription(req.description()); c.setCategory(req.category());
        c.setUserId(user.getId()); c.setUserEmail(user.getEmail());
        Instant now = Instant.now();
        c.setStatus(ComplaintStatus.OPEN); c.setCreatedAt(now); c.setUpdatedAt(now); c.setStatusSince(now);
        c.setNotificationPending(true);
        Complaint saved = complaints.save(c);
        notifications.notifyNewComplaint(saved);
        return saved;
    }

    public List<Complaint> mine(String email) {
        User user = user(email);
        return complaints.findByUserIdOrderByCreatedAtDesc(user.getId());
    }

    public List<Complaint> all() { return complaints.findAll(); }

    public ComplaintPageResponse activeComplaints(int page, int size) {
        validatePage(page, size);
        Query query = new Query(Criteria.where("status").in(
            ComplaintStatus.OPEN, ComplaintStatus.IN_PROGRESS, ComplaintStatus.RESOLVED,
            ComplaintStatus.REOPENED, ComplaintStatus.INCOMPLETE
        ));
        long total = mongoTemplate.count(query, Complaint.class);
        query.with(Sort.by(Sort.Order.desc("updatedAt"), Sort.Order.asc("_id")))
            .skip((long) page * size)
            .limit(size);
        List<Complaint> content = mongoTemplate.find(query, Complaint.class);
        return pageResponse(content, page, size, total);
    }

    public ComplaintPageResponse closedHistory(
        String search, String category, String submitter, String closureRange,
        String from, String to, String sort, int page, int size
    ) {
        validatePage(page, size);
        validateFilterLength("search", search, 254);
        validateFilterLength("category", category, 80);
        validateFilterLength("submitter", submitter, 254);

        String normalizedSort = sort == null ? "CLOSED_DESC" : sort.trim().toUpperCase();
        Sort mongoSort = switch (normalizedSort) {
            case "CLOSED_DESC" -> Sort.by(Sort.Direction.DESC, "closedAt").and(Sort.by(Sort.Direction.ASC, "_id"));
            case "CLOSED_ASC" -> Sort.by(Sort.Direction.ASC, "closedAt").and(Sort.by(Sort.Direction.ASC, "_id"));
            case "UPDATED_DESC" -> Sort.by(Sort.Direction.DESC, "updatedAt").and(Sort.by(Sort.Direction.ASC, "_id"));
            case "UPDATED_ASC" -> Sort.by(Sort.Direction.ASC, "updatedAt").and(Sort.by(Sort.Direction.ASC, "_id"));
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported sort field");
        };
        if (mongoTemplate == null)
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "History query service unavailable");

        Criteria criteria = Criteria.where("status").is(ComplaintStatus.CLOSED)
            .and("closedAt").ne(null);

        String normalizedSearch = normalize(search);
        if (!normalizedSearch.isEmpty()) {
            String regex = "(?i)" + Pattern.quote(normalizedSearch);
            Document idStringMatch = new Document("$regexMatch",
                new Document("input", new Document("$toString", "$_id"))
                    .append("regex", Pattern.quote(normalizedSearch))
                    .append("options", "i"));
            Criteria textSearch = new Criteria().orOperator(
                Criteria.where("title").regex(regex),
                Criteria.where("userEmail").regex(regex),
                Criteria.where("$expr").is(idStringMatch)
            );
            criteria = new Criteria().andOperator(criteria, textSearch);
        }

        String normalizedSubmitter = normalize(submitter);
        if (!normalizedSubmitter.isEmpty()) {
            criteria = criteria.and("userEmail").regex("(?i)" + java.util.regex.Pattern.quote(normalizedSubmitter));
        }

        String normalizedCategory = normalize(category);
        if (!normalizedCategory.isEmpty()) {
            if ("__OTHER__".equals(normalizedCategory)) {
                Criteria[] standardPatterns = STANDARD_CATEGORIES.stream()
                    .map(value -> Criteria.where("category").regex(
                        "^\\s*" + Pattern.quote(value) + "\\s*$", "i"))
                    .toArray(Criteria[]::new);
                Criteria customCategory = new Criteria().andOperator(
                    Criteria.where("category").exists(true).nin(java.util.Arrays.asList(null, "")),
                    new Criteria().norOperator(standardPatterns)
                );
                Criteria otherOrCustom = new Criteria().orOperator(
                    Criteria.where("category").regex("^\\s*Other\\s*$", "i"),
                    customCategory
                );
                criteria = new Criteria().andOperator(criteria, otherOrCustom);
            } else {
                criteria = new Criteria().andOperator(criteria,
                    Criteria.where("category").regex(
                        "^\\s*" + Pattern.quote(normalizedCategory) + "\\s*$", "i"));
            }
        }

        Criteria closureCriteria = closureDateCriteria(closureRange, from, to);
        if (closureCriteria != null) {
            criteria = new Criteria().andOperator(criteria, closureCriteria);
        }

        Query countQuery = new Query(criteria);
        long totalElements = mongoTemplate.count(countQuery, Complaint.class);

        Query pageQuery = new Query(criteria)
            .with(mongoSort)
            .skip((long) page * size)
            .limit(size);

        List<Complaint> content = mongoTemplate.find(pageQuery, Complaint.class);
        return pageResponse(content, page, size, totalElements);
    }

    private Criteria closureDateCriteria(String closureRange, String from, String to) {
        return closureDateCriteria(closureRange, from, to, LocalDate.now(BUSINESS_ZONE));
    }

    Criteria closureDateCriteria(String closureRange, String from, String to, LocalDate today) {
        String range = normalize(closureRange).toUpperCase();
        if ("ALL".equals(range) || range.isEmpty()) return null;

        Instant rangeEnd = Instant.now();
        Instant rangeStart;
        if ("TODAY".equals(range)) {
            rangeStart = today.atStartOfDay(BUSINESS_ZONE).toInstant();
            rangeEnd = today.plusDays(1).atStartOfDay(BUSINESS_ZONE).toInstant();
        } else if ("7_DAYS".equals(range)) {
            rangeStart = today.minusDays(6).atStartOfDay(BUSINESS_ZONE).toInstant();
            rangeEnd = today.plusDays(1).atStartOfDay(BUSINESS_ZONE).toInstant();
        } else if ("30_DAYS".equals(range)) {
            rangeStart = today.minusDays(29).atStartOfDay(BUSINESS_ZONE).toInstant();
            rangeEnd = today.plusDays(1).atStartOfDay(BUSINESS_ZONE).toInstant();
        } else if ("CUSTOM".equals(range)) {
            if (normalize(from).isEmpty() || normalize(to).isEmpty())
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Custom range requires from and to dates");
            try {
                LocalDate startDate = LocalDate.parse(normalize(from));
                LocalDate endDate = LocalDate.parse(normalize(to));
                if (endDate.isBefore(startDate))
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "From date must not be after to date");
                rangeStart = startDate.atStartOfDay(BUSINESS_ZONE).toInstant();
                rangeEnd = endDate.plusDays(1).atStartOfDay(BUSINESS_ZONE).toInstant();
            } catch (java.time.format.DateTimeParseException exception) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid custom date range");
            }
        } else {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported closure date range");
        }

        return Criteria.where("closedAt").gte(rangeStart).lt(rangeEnd);
    }

    private String normalize(String value) {
        return value == null ? "" : value.trim();
    }

    private void validatePage(int page, int size) {
        if (page < 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Page must be zero or greater");
        if (size < 1 || size > 100) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Size must be between 1 and 100");
    }

    private void validateFilterLength(String name, String value, int maxLength) {
        if (value != null && value.length() > maxLength)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, name + " exceeds the maximum length");
    }

    private ComplaintPageResponse pageResponse(List<Complaint> content, int page, int size, long totalElements) {
        int totalPages = (int) Math.min(Integer.MAX_VALUE, (totalElements + size - 1) / size);
        return new ComplaintPageResponse(content, page, size, totalElements, totalPages);
    }

    public Complaint getMine(String email, String id) {
        User user = user(email);
        Complaint c = get(id);
        if (!Objects.equals(c.getUserId(), user.getId()))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You cannot access this complaint");
        return c;
    }

    public Complaint getForSupport(String email, String id) {
        User support = user(email);
        if (support.getRole() != UserRole.SUPPORT)
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only support users can access complaints");
        return get(id);
    }

    public Complaint update(String supportEmail, String id, UpdateComplaintRequest req) {
        User support = user(supportEmail);
        if (support.getRole() != UserRole.SUPPORT)
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only support users can update complaints");
        Complaint c = get(id);
        ComplaintStatus previousStatus = c.getStatus();
        Instant now = Instant.now();
        c.setStatus(req.status());
        c.setSupportNote(req.supportNote());
        c.setHandledBy(support.getId());
        c.setUpdatedAt(now);
        if (req.status() != previousStatus) c.setStatusSince(now);
        if (req.status() == ComplaintStatus.CLOSED) {
            if (previousStatus != ComplaintStatus.CLOSED || c.getClosedAt() == null) c.setClosedAt(now);
        } else {
            c.setClosedAt(null);
        }
        return complaints.save(c);
    }

    public Complaint reopen(String email, String id) {
        Complaint c = getMine(email, id);
        if (c.getStatus() != ComplaintStatus.RESOLVED && c.getStatus() != ComplaintStatus.CLOSED)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only resolved or closed complaints can be reopened");
        Instant now = Instant.now();
        c.setStatus(ComplaintStatus.REOPENED); c.setUpdatedAt(now); c.setStatusSince(now);
        c.setClosedAt(null);
        return complaints.save(c);
    }

    private Complaint get(String id) {
        return complaints.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Complaint not found"));
    }
    private User user(String email) {
        return users.findByEmail(email).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
    }
}
