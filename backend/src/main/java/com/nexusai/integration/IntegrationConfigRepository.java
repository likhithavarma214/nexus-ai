package com.nexusai.integration;

import java.util.Optional;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface IntegrationConfigRepository extends MongoRepository<IntegrationConfig, String> {
    Optional<IntegrationConfig> findByWorkspaceIdAndType(String workspaceId, String type);
}
