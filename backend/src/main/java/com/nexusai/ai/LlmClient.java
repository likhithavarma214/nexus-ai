package com.nexusai.ai;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

/** Thin OpenAI-compatible chat client (works with Ollama, OpenAI, Azure-compatible gateways). */
@Service
public class LlmClient {
    private static final Logger log = LoggerFactory.getLogger(LlmClient.class);

    @Value("${nexus.ai.base-url}") private String baseUrl;
    @Value("${nexus.ai.api-key:}") private String apiKey;
    @Value("${nexus.ai.model:gpt-4o-mini}") private String model;
    @Value("${nexus.ai.timeout-seconds:120}") private int timeoutSeconds;

    private RestClient client;

    public static class LlmException extends RuntimeException {
        public LlmException(String message, Throwable cause) { super(message, cause); }
    }

    private RestClient client() {
        if (client == null) {
            SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
            f.setConnectTimeout((int) Duration.ofSeconds(4).toMillis());
            f.setReadTimeout((int) Duration.ofSeconds(timeoutSeconds).toMillis());
            client = RestClient.builder().requestFactory(f).build();
        }
        return client;
    }

    public boolean configured() { return apiKey != null && !apiKey.isBlank(); }
    public String model() { return model; }
    public String baseUrl() { return baseUrl; }

    /** Sends a chat completion. Throws LlmException on any provider/network failure. */
    public String complete(List<Map<String, Object>> messages, int maxTokens) {
        if (!configured()) throw new LlmException("AI provider is not configured", null);
        try {
            Map<?, ?> response = client().post()
                .uri(baseUrl.replaceAll("/$", "") + "/chat/completions")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("model", model, "messages", messages, "temperature", 0.2, "max_tokens", maxTokens))
                .retrieve().body(Map.class);
            if (response == null || !(response.get("choices") instanceof List<?> choices) || choices.isEmpty()) {
                throw new IllegalStateException("empty response from provider");
            }
            Object message = ((Map<?, ?>) choices.get(0)).get("message");
            String content = String.valueOf(((Map<?, ?>) message).get("content")).trim();
            if (content.isEmpty() || "null".equals(content)) throw new IllegalStateException("blank completion");
            return content;
        } catch (Exception ex) {
            log.warn("LLM request failed ({} / {}): {}", baseUrl, model, ex.toString());
            throw new LlmException("AI provider request failed", ex);
        }
    }

    public String complete(String system, String user, int maxTokens) {
        return complete(List.of(Map.of("role", "system", "content", system), Map.of("role", "user", "content", user)), maxTokens);
    }

    private volatile boolean lastReachable;
    private volatile long lastProbe;

    /** Lightweight reachability probe used by the admin and integrations screens (cached for 20 s). */
    public boolean reachable() {
        long now = System.currentTimeMillis();
        if (now - lastProbe < 20_000) return lastReachable;
        boolean ok;
        try {
            SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
            f.setConnectTimeout(3000);
            f.setReadTimeout(8000);
            RestClient.builder().requestFactory(f).build().get()
                .uri(baseUrl.replaceAll("/$", "") + "/models")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .retrieve().toBodilessEntity();
            ok = true;
        } catch (Exception e) {
            ok = false;
        }
        lastReachable = ok;
        lastProbe = System.currentTimeMillis();
        return ok;
    }

    /** Loads a local model into memory at startup so the first user question is not a cold start. */
    @EventListener(ApplicationReadyEvent.class)
    public void warmUp() {
        if (!configured()) return;
        CompletableFuture.runAsync(() -> {
            try {
                complete("Reply with one word.", "ping", 1);
                log.info("AI model {} is warm and reachable at {}", model, baseUrl);
            } catch (Exception e) {
                log.warn("AI model warm-up skipped: provider not reachable at {}", baseUrl);
            }
        });
    }
}
