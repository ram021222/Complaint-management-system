package com.complaintmanagement.backend.repository;
import com.complaintmanagement.backend.model.Complaint;
import org.springframework.data.mongodb.repository.MongoRepository;
import java.util.List;
public interface ComplaintRepository extends MongoRepository<Complaint, String> {
    List<Complaint> findByUserIdOrderByCreatedAtDesc(String userId);
}
