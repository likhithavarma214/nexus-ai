package com.nexusai.extraction;

import java.util.List;
import java.util.Optional;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface ExtractionRepository extends MongoRepository<ExtractionRecord, String> {
    List<ExtractionRecord> findByWorkspaceIdOrderByUpdatedAtDesc(String workspaceId);
    Optional<ExtractionRecord> findByWorkspaceIdAndDocumentId(String workspaceId, String documentId);
}
