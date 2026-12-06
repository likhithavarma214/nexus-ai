package com.nexusai.compare;

import java.util.Map;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/compare")
public class CompareController {
    private final CompareService service;

    public CompareController(CompareService service) {
        this.service = service;
    }

    public record CompareRequest(String leftId, String rightId) {}

    /** Deterministic clause-level diff (fast). */
    @PostMapping
    public Map<String, Object> compare(@RequestBody CompareRequest req,
                                       @RequestAttribute("nexus.workspaceId") String workspace,
                                       @RequestAttribute("nexus.displayName") String name,
                                       @RequestAttribute("nexus.role") String role) {
        return service.run(req.leftId(), req.rightId(), workspace, name, role, false);
    }

    /** Same diff plus a natural-language summary (AI when available, rule-based otherwise). */
    @PostMapping("/summary")
    public Map<String, Object> summary(@RequestBody CompareRequest req,
                                       @RequestAttribute("nexus.workspaceId") String workspace,
                                       @RequestAttribute("nexus.displayName") String name,
                                       @RequestAttribute("nexus.role") String role) {
        return service.run(req.leftId(), req.rightId(), workspace, name, role, true);
    }
}
