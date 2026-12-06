package com.nexusai.workflow;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

@Document(collection = "workflow_runs")
@CompoundIndex(name = "workspace_started_idx", def = "{'workspaceId':1,'startedAt':-1}")
public class WorkflowRun {
    public record Step(String name, String status, String detail) {}

    @Id private String id;
    private String workspaceId;
    private String workflowId;
    private String workflowName;
    private String documentId;
    private String documentTitle;
    /** Running | Awaiting approval | Completed | Rejected | Failed */
    private String status = "Running";
    private String triggeredBy;
    private List<Step> steps = new ArrayList<>();
    private Instant startedAt = Instant.now();
    private Instant finishedAt;

    public WorkflowRun() {}

    public WorkflowRun(String workspaceId, String workflowId, String workflowName, String documentId, String documentTitle, String triggeredBy) {
        this.workspaceId = workspaceId;
        this.workflowId = workflowId;
        this.workflowName = workflowName;
        this.documentId = documentId;
        this.documentTitle = documentTitle;
        this.triggeredBy = triggeredBy;
    }

    public String getId() { return id; }
    public String getWorkspaceId() { return workspaceId; }
    public String getWorkflowId() { return workflowId; }
    public String getWorkflowName() { return workflowName; }
    public String getDocumentId() { return documentId; }
    public String getDocumentTitle() { return documentTitle; }
    public String getStatus() { return status; }
    public String getTriggeredBy() { return triggeredBy; }
    public List<Step> getSteps() { return steps; }
    public Instant getStartedAt() { return startedAt; }
    public Instant getFinishedAt() { return finishedAt; }

    public void addStep(String name, String status, String detail) { steps.add(new Step(name, status, detail)); }

    public void finish(String status) {
        this.status = status;
        this.finishedAt = Instant.now();
    }
}
