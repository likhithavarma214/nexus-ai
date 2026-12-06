package com.nexusai.mcp;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Model Context Protocol server (JSON-RPC 2.0 over HTTP POST): initialize, tools/list, tools/call.
 * Authenticated with the same bearer token as the rest of the API, so every tool is permission-scoped.
 */
@RestController
@RequestMapping("/api/v1/mcp")
public class McpController {
    private final ToolService tools;
    private final ObjectMapper mapper = new ObjectMapper();

    public McpController(ToolService tools) {
        this.tools = tools;
    }

    @PostMapping
    @SuppressWarnings("unchecked")
    public Map<String, Object> rpc(@RequestBody Map<String, Object> req,
                                   @RequestAttribute("nexus.workspaceId") String workspace,
                                   @RequestAttribute("nexus.displayName") String name,
                                   @RequestAttribute("nexus.role") String role) {
        Object id = req.get("id");
        String method = String.valueOf(req.get("method"));
        Map<String, Object> params = req.get("params") instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of();
        try {
            Object result = switch (method) {
                case "initialize" -> Map.of("protocolVersion", "2024-11-05",
                    "serverInfo", Map.of("name", "nexus-ai-mcp", "version", "1.0.0"),
                    "capabilities", Map.of("tools", Map.of()));
                case "ping" -> Map.of();
                case "tools/list" -> Map.of("tools", tools.tools().stream().map(t -> Map.of(
                    "name", t.name(), "description", t.description(), "inputSchema", t.inputSchema())).toList());
                case "tools/call" -> {
                    Object out = tools.call(String.valueOf(params.get("name")),
                        params.get("arguments") instanceof Map<?, ?> a ? (Map<String, Object>) a : Map.of(),
                        new ToolService.Caller(workspace, name, role));
                    yield Map.of("content", List.of(Map.of("type", "text", "text", mapper.writeValueAsString(out))), "isError", false);
                }
                default -> throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Method not found: " + method);
            };
            return envelope(id, result, null);
        } catch (ResponseStatusException e) {
            int code = e.getStatusCode().value() == 404 ? -32601 : -32602;
            return envelope(id, null, Map.of("code", code, "message", String.valueOf(e.getReason())));
        } catch (Exception e) {
            return envelope(id, null, Map.of("code", -32603, "message", "Tool execution failed"));
        }
    }

    /** Convenience REST path used by the "try a tool" panel in the UI. */
    @PostMapping("/tools/{tool}")
    public Object invoke(@PathVariable String tool, @RequestBody(required = false) Map<String, Object> args,
                         @RequestAttribute("nexus.workspaceId") String workspace,
                         @RequestAttribute("nexus.displayName") String name,
                         @RequestAttribute("nexus.role") String role) {
        return tools.call(tool, args, new ToolService.Caller(workspace, name, role));
    }

    private static Map<String, Object> envelope(Object id, Object result, Object error) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("jsonrpc", "2.0");
        m.put("id", id);
        if (error != null) m.put("error", error); else m.put("result", result);
        return m;
    }
}
