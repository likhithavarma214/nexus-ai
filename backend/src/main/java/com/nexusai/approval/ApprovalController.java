package com.nexusai.approval;

import com.nexusai.activity.ActivityLogService;
import com.nexusai.workflow.WorkflowEngine;
import java.util.List;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/approvals")
public class ApprovalController {
    private final ApprovalRepository repository;
    private final WorkflowEngine engine;
    private final ActivityLogService activity;

    public ApprovalController(ApprovalRepository repository, WorkflowEngine engine, ActivityLogService activity) {
        this.repository = repository;
        this.engine = engine;
        this.activity = activity;
    }

    public record Decision(String decision, String comment) {}

    @GetMapping
    public List<ApprovalRecord> list(@RequestAttribute("nexus.workspaceId") String workspace) {
        return repository.findByWorkspaceIdOrderByCreatedAtDesc(workspace).stream().limit(50).toList();
    }

    @PostMapping("/{id}/decision")
    public ApprovalRecord decide(@PathVariable String id, @RequestBody Decision body,
                                 @RequestAttribute("nexus.workspaceId") String workspace,
                                 @RequestAttribute("nexus.displayName") String name) {
        if (body.decision() == null || !Set.of("Approved", "Rejected").contains(body.decision())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Decision must be Approved or Rejected");
        }
        ApprovalRecord a = repository.findById(id).filter(x -> workspace.equals(x.getWorkspaceId()))
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Approval not found"));
        if (!"Pending".equals(a.getStatus())) throw new ResponseStatusException(HttpStatus.CONFLICT, "This request was already decided");
        String comment = body.comment() == null ? "" : body.comment().trim();
        a.decide(body.decision(), name, comment.length() > 300 ? comment.substring(0, 300) : comment);
        ApprovalRecord saved = repository.save(a);
        activity.record(workspace, "Approval " + body.decision().toLowerCase(), saved.getDocumentTitle(), "workflow", name);
        engine.onDecision(saved, "Approved".equals(body.decision()));
        return saved;
    }
}
