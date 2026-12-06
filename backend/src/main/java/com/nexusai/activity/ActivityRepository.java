package com.nexusai.activity;

import java.util.List;
import java.time.Instant;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface ActivityRepository extends MongoRepository<ActivityRecord, String> {
    List<ActivityRecord> findTop10ByWorkspaceIdOrderByCreatedAtDesc(String workspaceId);
    List<ActivityRecord> findByWorkspaceIdOrderByCreatedAtDesc(String workspaceId, Pageable pageable);
    long countByWorkspaceIdAndTypeAndCreatedAtAfter(String workspaceId, String type, Instant after);
    List<ActivityRecord> findByWorkspaceIdAndTypeAndCreatedAtAfter(String workspaceId, String type, Instant after);
}
