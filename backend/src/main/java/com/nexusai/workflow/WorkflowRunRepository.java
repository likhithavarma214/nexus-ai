package com.nexusai.workflow;

import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface WorkflowRunRepository extends MongoRepository<WorkflowRun, String> {
    List<WorkflowRun> findByWorkspaceIdOrderByStartedAtDesc(String workspaceId, Pageable pageable);
}
