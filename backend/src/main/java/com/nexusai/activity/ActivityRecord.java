package com.nexusai.activity;

import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

@Document(collection = "workspace_activities")
@CompoundIndex(name = "workspace_created_idx", def = "{'workspaceId':1,'createdAt':-1}")
public class ActivityRecord {
    @Id private String id;
    private String workspaceId;
    private String title;
    private String detail;
    private String type;
    private String actor;
    private Instant createdAt;

    public ActivityRecord() {}
    public ActivityRecord(String workspaceId, String title, String detail, String type, String actor) {
        this.workspaceId = workspaceId;
        this.title = title;
        this.detail = detail;
        this.type = type;
        this.actor = actor;
        this.createdAt = Instant.now();
    }
    public String getId() { return id; }
    public String getWorkspaceId() { return workspaceId; }
    public String getTitle() { return title; }
    public String getDetail() { return detail; }
    public String getType() { return type; }
    public String getActor() { return actor; }
    public Instant getCreatedAt() { return createdAt; }
}
