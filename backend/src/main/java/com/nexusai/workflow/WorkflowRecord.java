package com.nexusai.workflow;

import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

@Document(collection = "workflows")
public class WorkflowRecord {
    @Id private String id;
    private String workspaceId;
    private String name;
    private String trigger;
    private boolean enabled;
    private Instant createdAt;
    /** AI processing step: "Extract data" | "Summarize" | "Classify". */
    private String action = "Extract data";
    private boolean requireApproval = true;
    private int runCount;
    private Instant lastRunAt;

    public WorkflowRecord() {}

    public WorkflowRecord(String workspaceId, String name, String trigger, boolean enabled) {
        this.workspaceId = workspaceId;
        this.name = name;
        this.trigger = trigger;
        this.enabled = enabled;
        this.createdAt = Instant.now();
    }

    public String getId() { return id; }
    public String getWorkspaceId() { return workspaceId; }
    public String getName() { return name; }
    public String getTrigger() { return trigger; }
    public boolean isEnabled() { return enabled; }
    public Instant getCreatedAt() { return createdAt; }
    public String getAction() { return action; }
    public boolean isRequireApproval() { return requireApproval; }
    public int getRunCount() { return runCount; }
    public Instant getLastRunAt() { return lastRunAt; }

    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public void setName(String name) { this.name = name; }
    public void setTrigger(String trigger) { this.trigger = trigger; }
    public void setAction(String action) { this.action = action; }
    public void setRequireApproval(boolean requireApproval) { this.requireApproval = requireApproval; }
    public void markRun() { this.runCount++; this.lastRunAt = Instant.now(); }
}
