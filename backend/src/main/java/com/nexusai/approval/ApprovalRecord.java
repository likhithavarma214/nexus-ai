package com.nexusai.approval;

import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

@Document(collection = "approvals")
@CompoundIndex(name = "workspace_created_idx", def = "{'workspaceId':1,'createdAt':-1}")
public class ApprovalRecord {
    @Id private String id;
    private String workspaceId;
    private String title;
    private String summary;
    private String workflowName;
    private String workflowRunId;
    private String documentId;
    private String documentTitle;
    private String status = "Pending"; // Pending | Approved | Rejected
    private String requestedBy;
    private String decidedBy;
    private String comment;
    private Instant createdAt = Instant.now();
    private Instant decidedAt;

    public ApprovalRecord() {}

    public ApprovalRecord(String workspaceId, String title, String summary, String workflowName, String workflowRunId,
                          String documentId, String documentTitle, String requestedBy) {
        this.workspaceId = workspaceId;
        this.title = title;
        this.summary = summary;
        this.workflowName = workflowName;
        this.workflowRunId = workflowRunId;
        this.documentId = documentId;
        this.documentTitle = documentTitle;
        this.requestedBy = requestedBy;
    }

    public String getId() { return id; }
    public String getWorkspaceId() { return workspaceId; }
    public String getTitle() { return title; }
    public String getSummary() { return summary; }
    public String getWorkflowName() { return workflowName; }
    public String getWorkflowRunId() { return workflowRunId; }
    public String getDocumentId() { return documentId; }
    public String getDocumentTitle() { return documentTitle; }
    public String getStatus() { return status; }
    public String getRequestedBy() { return requestedBy; }
    public String getDecidedBy() { return decidedBy; }
    public String getComment() { return comment; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getDecidedAt() { return decidedAt; }

    public void decide(String status, String by, String comment) {
        this.status = status;
        this.decidedBy = by;
        this.comment = comment;
        this.decidedAt = Instant.now();
    }
}
