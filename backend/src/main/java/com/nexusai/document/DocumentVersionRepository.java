package com.nexusai.document;
import java.util.List;
import org.springframework.data.mongodb.repository.MongoRepository;
public interface DocumentVersionRepository extends MongoRepository<DocumentVersionRecord,String> { List<DocumentVersionRecord> findByDocumentIdOrderByVersionNumberDesc(String documentId); }
