package com.nexusai.workflow;
import java.util.List;
import org.springframework.data.mongodb.repository.MongoRepository;
public interface WorkflowRepository extends MongoRepository<WorkflowRecord,String>{List<WorkflowRecord> findByWorkspaceIdOrderByCreatedAtDesc(String workspaceId);}
