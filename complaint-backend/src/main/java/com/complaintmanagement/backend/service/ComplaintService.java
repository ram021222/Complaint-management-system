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
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Set;

@Service
public class ComplaintService {
    private final ComplaintRepository complaints;
    private final UserRepository users;
    private final MongoTemplate mongoTemplate;

    private static final Set<String> STANDARD_CATEGORIES = Set.of(
        "Internet / Wi-Fi", "Electricity", "Water Supply", "Hostel / Accommodation",
        "Food / Canteen", "Classroom / Infrastructure", "Transport", "Fees / Accounts",
        "Academic / Faculty", "Maintenance", "Security", "Other"
    );

    @Autowired
    public ComplaintService(ComplaintRepository complaints, UserRepository users, MongoTemplate mongoTemplate) {
        this.complaints = complaints;
        this.users = users;
        this.mongoTemplate = mongoTemplate;
    }

    public ComplaintService(ComplaintRepository complaints, UserRepository users) {
        this.complaints = complaints;
        this.users = users;
        this.mongoTemplate = null;
    }

    public Complaint create(String email, CreateComplaintRequest req) {
        User user = user(email);
        Complaint c = new Complaint();
        c.setTitle(req.title()); c.setDescription(req.description()); c.setCategory(req.category());
        c.setUserId(user.getId()); c.setUserEmail(user.getEmail());
        Instant now = Instant.now();
        c.setStatus(ComplaintStatus.OPEN); c.setCreatedAt(now); c.setUpdatedAt(now);
        return complaints.save(c);
    }

    public List<Complaint> mine(String email) {
        User user = user(email);
        return complaints.findByUserIdOrderByCreatedAtDesc(user.getId());
    }

    public List<Complaint> all() { return complaints.findAll(); }

    public ComplaintPageResponse closedHistory(
        String search, String category, String submitter, String closureRange,
        String from, String to, String sort, int page, int size
    ) {
        if (page < 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Page must be zero or greater");
        if (size < 1 || size > 100) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Size must be between 1 and 100");

        String normalizedSort = sort == null ? "CLOSED_DESC" : sort.trim().toUpperCase();
        Sort mongoSort = switch (normalizedSort) {
            case "CLOSED_DESC" -> Sort.by(Sort.Direction.DESC, "closedAt");
            case "CLOSED_ASC" -> Sort.by(Sort.Direction.ASC, "closedAt");
            case "UPDATED_DESC" -> Sort.by(Sort.Direction.DESC, "updatedAt");
            case "UPDATED_ASC" -> Sort.by(Sort.Direction.ASC, "updatedAt");
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported sort field");
        };
        if (mongoTemplate == null)
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "History query service unavailable");

        Criteria criteria = Criteria.where("status").is(ComplaintStatus.CLOSED)
            .and("closedAt").ne(null);

        String normalizedSearch = normalize(search);
        if (!normalizedSearch.isEmpty()) {
            String regex = "(?i)" + java.util.regex.Pattern.quote(normalizedSearch);
            criteria = criteria.andOperator(
                new Criteria().orOperator(
                    Criteria.where("title").regex(regex),
                    Criteria.where("_id").regex(regex),
                    Criteria.where("userEmail").regex(regex)
                )
            );
        }

        String normalizedSubmitter = normalize(submitter);
        if (!normalizedSubmitter.isEmpty()) {
            criteria = criteria.and("userEmail").regex("(?i)" + java.util.regex.Pattern.quote(normalizedSubmitter));
        }

        String normalizedCategory = normalize(category);
        if (!normalizedCategory.isEmpty()) {
            if ("__OTHER__".equals(normalizedCategory)) {
                criteria = criteria.and("category").nin(STANDARD_CATEGORIES.toArray());
            } else {
                criteria = criteria.and("category").is(normalizedCategory);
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
        int totalPages = size == 0 ? 0 : (int) ((totalElements + size - 1) / size);
        return new ComplaintPageResponse(content, page, size, totalElements, totalPages);
    }

    private Criteria closureDateCriteria(String closureRange, String from, String to) {
        String range = normalize(closureRange).toUpperCase();
        if ("ALL".equals(range) || range.isEmpty()) return null;

        Instant rangeEnd = Instant.now();
        Instant rangeStart;
        if ("TODAY".equals(range)) {
            rangeStart = LocalDate.now(ZoneOffset.UTC).atStartOfDay(ZoneOffset.UTC).toInstant();
        } else if ("7_DAYS".equals(range)) {
            rangeStart = LocalDate.now(ZoneOffset.UTC).minusDays(6).atStartOfDay(ZoneOffset.UTC).toInstant();
        } else if ("30_DAYS".equals(range)) {
            rangeStart = LocalDate.now(ZoneOffset.UTC).minusDays(29).atStartOfDay(ZoneOffset.UTC).toInstant();
        } else if ("CUSTOM".equals(range)) {
            if (normalize(from).isEmpty() || normalize(to).isEmpty())
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Custom range requires from and to dates");
            try {
                LocalDate startDate = LocalDate.parse(normalize(from));
                LocalDate endDate = LocalDate.parse(normalize(to));
                if (endDate.isBefore(startDate))
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "From date must not be after to date");
                rangeStart = startDate.atStartOfDay(ZoneOffset.UTC).toInstant();
                rangeEnd = endDate.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();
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

    public Complaint getMine(String email, String id) {
        User user = user(email);
        Complaint c = get(id);
        if (!Objects.equals(c.getUserId(), user.getId()))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You cannot access this complaint");
        return c;
    }

    public Complaint update(String supportEmail, String id, UpdateComplaintRequest req) {
        User support = user(supportEmail);
        if (support.getRole() != UserRole.SUPPORT)
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only support users can update complaints");
        Complaint c = get(id);
        Instant now = Instant.now();
        c.setStatus(req.status());
        c.setSupportNote(req.supportNote());
        c.setHandledBy(support.getId());
        c.setUpdatedAt(now);
        c.setClosedAt(req.status() == ComplaintStatus.CLOSED ? now : null);
        return complaints.save(c);
    }

    public Complaint reopen(String email, String id) {
        Complaint c = getMine(email, id);
        if (c.getStatus() != ComplaintStatus.RESOLVED && c.getStatus() != ComplaintStatus.CLOSED)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only resolved or closed complaints can be reopened");
        c.setStatus(ComplaintStatus.REOPENED); c.setUpdatedAt(Instant.now());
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
