package com.nexusai.document;
import java.util.List;
import org.springframework.data.mongodb.repository.MongoRepository;
public interface DocumentRepository extends MongoRepository<DocumentRecord,String> { List<DocumentRecord> findByWorkspaceIdOrderByCreatedAtDesc(String workspaceId); }
