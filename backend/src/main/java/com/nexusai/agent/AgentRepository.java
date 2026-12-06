package com.nexusai.agent;

import java.util.List;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface AgentRepository extends MongoRepository<AgentRecord, String> {
    List<AgentRecord> findByWorkspaceIdOrderByCreatedAtAsc(String workspaceId);
}
