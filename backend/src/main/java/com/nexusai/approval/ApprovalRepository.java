package com.nexusai.approval;

import java.util.List;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface ApprovalRepository extends MongoRepository<ApprovalRecord, String> {
    List<ApprovalRecord> findByWorkspaceIdOrderByCreatedAtDesc(String workspaceId);
    long countByWorkspaceIdAndStatus(String workspaceId, String status);
}
