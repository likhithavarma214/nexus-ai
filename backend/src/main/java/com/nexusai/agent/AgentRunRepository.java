package com.nexusai.agent;

import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface AgentRunRepository extends MongoRepository<AgentRun, String> {
    List<AgentRun> findByWorkspaceIdOrderByStartedAtDesc(String workspaceId, Pageable pageable);
}
