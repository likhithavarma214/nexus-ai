package com.nexusai.integration;

import java.time.Duration;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

/** Posts workflow notifications to Slack when an incoming webhook has been connected. */
@Service
public class NotificationService {
    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);
    public static final String SLACK_PREFIX = "https://hooks.slack.com/";

    private final IntegrationConfigRepository configs;
    private final RestClient client;

    public NotificationService(IntegrationConfigRepository configs) {
        this.configs = configs;
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout((int) Duration.ofSeconds(4).toMillis());
        f.setReadTimeout((int) Duration.ofSeconds(8).toMillis());
        this.client = RestClient.builder().requestFactory(f).build();
    }

    public boolean slackConnected(String workspaceId) {
        return configs.findByWorkspaceIdAndType(workspaceId, "slack").isPresent();
    }

    /** Best effort: returns false (and never throws) if Slack is not connected or the post fails. */
    public boolean notifySlack(String workspaceId, String text) {
        return configs.findByWorkspaceIdAndType(workspaceId, "slack").map(c -> post(c.getWebhookUrl(), text)).orElse(false);
    }

    public boolean post(String webhookUrl, String text) {
        if (webhookUrl == null || !webhookUrl.startsWith(SLACK_PREFIX)) return false;
        try {
            client.post().uri(webhookUrl).contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("text", text)).retrieve().toBodilessEntity();
            return true;
        } catch (Exception e) {
            log.warn("Slack notification failed: {}", e.toString());
            return false;
        }
    }
}
