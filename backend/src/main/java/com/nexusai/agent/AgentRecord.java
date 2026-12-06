package com.nexusai.agent;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

@Document(collection = "agents")
@CompoundIndex(name = "workspace_created_idx", def = "{'workspaceId':1,'createdAt':1}")
public class AgentRecord {
    @Id private String id;
    private String workspaceId;
    private String name;
    private String description;
    /** summarize | extract | classify | answer */
    private String task;
    private String instructions;
    private List<String> tools = new ArrayList<>();
    private boolean enabled = true;
    private Instant createdAt = Instant.now();

    public AgentRecord() {}

    public AgentRecord(String workspaceId, String name, String description, String task, String instructions, List<String> tools) {
        this.workspaceId = workspaceId;
        this.name = name;
        this.description = description;
        this.task = task;
        this.instructions = instructions;
        this.tools = tools;
    }

    public String getId() { return id; }
    public String getWorkspaceId() { return workspaceId; }
    public String getName() { return name; }
    public String getDescription() { return description; }
    public String getTask() { return task; }
    public String getInstructions() { return instructions; }
    public List<String> getTools() { return tools; }
    public boolean isEnabled() { return enabled; }
    public Instant getCreatedAt() { return createdAt; }

    public void setName(String v) { name = v; }
    public void setDescription(String v) { description = v; }
    public void setTask(String v) { task = v; }
    public void setInstructions(String v) { instructions = v; }
    public void setTools(List<String> v) { tools = v; }
    public void setEnabled(boolean v) { enabled = v; }
}
