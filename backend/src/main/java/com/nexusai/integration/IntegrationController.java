package com.nexusai.integration;

import com.nexusai.activity.ActivityLogService;
import com.nexusai.ai.LlmClient;
import com.nexusai.common.DocAccess;
import com.nexusai.mcp.ToolService;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/integrations")
public class IntegrationController {
    private final IntegrationConfigRepository configs;
    private final NotificationService notifications;
    private final ToolService tools;
    private final LlmClient llm;
    private final ActivityLogService activity;

    public IntegrationController(IntegrationConfigRepository configs, NotificationService notifications, ToolService tools,
                                 LlmClient llm, ActivityLogService activity) {
        this.configs = configs;
        this.notifications = notifications;
        this.tools = tools;
        this.llm = llm;
        this.activity = activity;
    }

    public record SlackRequest(String webhookUrl) {}

    @GetMapping
    public Map<String, Object> overview(@RequestAttribute("nexus.workspaceId") String workspace) {
        List<Map<String, Object>> connectors = new ArrayList<>();
        IntegrationConfig slack = configs.findByWorkspaceIdAndType(workspace, "slack").orElse(null);
        connectors.add(connector("slack", "Slack", "Post workflow approvals and results to a channel via an incoming webhook.",
            slack != null ? "Connected" : "Not connected", slack == null ? null : "Webhook ending …" + tail(slack.getWebhookUrl()),
            slack == null ? null : slack.getConnectedAt(), true));
        connectors.add(connector("sharepoint", "SharePoint", "Import and sync document libraries. Requires a Microsoft Entra app registration (OAuth client id/secret).",
            "Needs setup", null, null, false));
        connectors.add(connector("google-drive", "Google Drive", "Import and sync Drive folders. Requires a Google Cloud OAuth client.",
            "Needs setup", null, null, false));

        Map<String, Object> mcp = new LinkedHashMap<>();
        mcp.put("endpoint", "/api/v1/mcp");
        mcp.put("protocol", "JSON-RPC 2.0 · MCP 2024-11-05");
        mcp.put("tools", tools.tools());

        Map<String, Object> ai = new LinkedHashMap<>();
        ai.put("provider", llm.baseUrl());
        ai.put("model", llm.model());
        ai.put("configured", llm.configured());
        ai.put("reachable", llm.configured() && llm.reachable());

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("connectors", connectors);
        out.put("mcp", mcp);
        out.put("ai", ai);
        return out;
    }

    @PostMapping("/slack")
    public Map<String, Object> connectSlack(@RequestBody SlackRequest req,
                                            @RequestAttribute("nexus.workspaceId") String workspace,
                                            @RequestAttribute("nexus.displayName") String name,
                                            @RequestAttribute("nexus.role") String role) {
        requireAdmin(role);
        String url = req.webhookUrl() == null ? "" : req.webhookUrl().trim();
        if (!url.startsWith(NotificationService.SLACK_PREFIX) || url.length() < 40) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a Slack incoming-webhook URL (https://hooks.slack.com/services/…)");
        }
        if (!notifications.post(url, ":link: Nexus AI is now connected to this channel.")) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Slack did not accept the test message. Check the webhook URL and try again.");
        }
        IntegrationConfig cfg = configs.findByWorkspaceIdAndType(workspace, "slack").orElseGet(() -> new IntegrationConfig(workspace, "slack", url, name));
        cfg.setWebhookUrl(url);
        cfg.setConnectedBy(name);
        cfg.setConnectedAt(Instant.now());
        configs.save(cfg);
        activity.record(workspace, "Integration connected", "Slack", "integration", name);
        return Map.of("status", "Connected");
    }

    @DeleteMapping("/slack")
    public Map<String, Object> disconnectSlack(@RequestAttribute("nexus.workspaceId") String workspace,
                                               @RequestAttribute("nexus.displayName") String name,
                                               @RequestAttribute("nexus.role") String role) {
        requireAdmin(role);
        configs.findByWorkspaceIdAndType(workspace, "slack").ifPresent(configs::delete);
        activity.record(workspace, "Integration disconnected", "Slack", "integration", name);
        return Map.of("status", "Not connected");
    }

    private static void requireAdmin(String role) {
        if (!DocAccess.isAdmin(role)) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only workspace administrators can change integrations");
    }

    private static String tail(String url) {
        return url == null || url.length() < 6 ? "" : url.substring(url.length() - 4);
    }

    private static Map<String, Object> connector(String id, String name, String description, String status, String detail,
                                                 Instant connectedAt, boolean configurable) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("name", name);
        m.put("description", description);
        m.put("status", status);
        m.put("detail", detail);
        m.put("connectedAt", connectedAt);
        m.put("configurable", configurable);
        return m;
    }
}
