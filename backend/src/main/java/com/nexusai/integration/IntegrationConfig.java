package com.nexusai.integration;

import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

@Document(collection = "integration_configs")
@CompoundIndex(name = "workspace_type_idx", def = "{'workspaceId':1,'type':1}", unique = true)
public class IntegrationConfig {
    @Id private String id;
    private String workspaceId;
    private String type;
    private String webhookUrl;
    private String connectedBy;
    private Instant connectedAt = Instant.now();

    public IntegrationConfig() {}

    public IntegrationConfig(String workspaceId, String type, String webhookUrl, String connectedBy) {
        this.workspaceId = workspaceId;
        this.type = type;
        this.webhookUrl = webhookUrl;
        this.connectedBy = connectedBy;
    }

    public String getId() { return id; }
    public String getWorkspaceId() { return workspaceId; }
    public String getType() { return type; }
    public String getWebhookUrl() { return webhookUrl; }
    public String getConnectedBy() { return connectedBy; }
    public Instant getConnectedAt() { return connectedAt; }
    public void setWebhookUrl(String v) { webhookUrl = v; }
    public void setConnectedBy(String v) { connectedBy = v; }
    public void setConnectedAt(Instant v) { connectedAt = v; }
}
