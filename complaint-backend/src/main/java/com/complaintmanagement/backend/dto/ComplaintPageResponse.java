package com.complaintmanagement.backend.dto;

import com.complaintmanagement.backend.model.Complaint;
import java.util.List;

public record ComplaintPageResponse(
    List<Complaint> content,
    int page,
    int size,
    long totalElements,
    int totalPages
) {}
