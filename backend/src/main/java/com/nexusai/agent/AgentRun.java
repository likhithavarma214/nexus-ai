package com.nexusai.agent;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

@Document(collection = "agent_runs")
@CompoundIndex(name = "workspace_started_idx", def = "{'workspaceId':1,'startedAt':-1}")
public class AgentRun {
    @Id private String id;
    private String workspaceId;
    private String agentId;
    private String agentName;
    private String task;
    private String input;
    /** Running | Completed | Failed */
    private String status = "Running";
    private String output;
    private List<String> steps = new ArrayList<>();
    private String triggeredBy;
    private Instant startedAt = Instant.now();
    private long durationMs;

    public AgentRun() {}

    public AgentRun(String workspaceId, AgentRecord agent, String input, String triggeredBy) {
        this.workspaceId = workspaceId;
        this.agentId = agent.getId();
        this.agentName = agent.getName();
        this.task = agent.getTask();
        this.input = input;
        this.triggeredBy = triggeredBy;
    }

    public String getId() { return id; }
    public String getWorkspaceId() { return workspaceId; }
    public String getAgentId() { return agentId; }
    public String getAgentName() { return agentName; }
    public String getTask() { return task; }
    public String getInput() { return input; }
    public String getStatus() { return status; }
    public String getOutput() { return output; }
    public List<String> getSteps() { return steps; }
    public String getTriggeredBy() { return triggeredBy; }
    public Instant getStartedAt() { return startedAt; }
    public long getDurationMs() { return durationMs; }

    public void step(String s) { steps.add(s); }

    public void complete(String status, String output) {
        this.status = status;
        this.output = output;
        this.durationMs = System.currentTimeMillis() - startedAt.toEpochMilli();
    }
}
