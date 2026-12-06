package com.nexusai.workflow;

import com.nexusai.activity.ActivityLogService;
import com.nexusai.common.TextService;
import com.nexusai.document.DocumentRecord;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Set;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/workflows")
public class WorkflowController {
    private static final Set<String> ACTIONS = Set.of("Extract data", "Summarize", "Classify");

    private final WorkflowRepository repository;
    private final WorkflowRunRepository runs;
    private final WorkflowEngine engine;
    private final TextService texts;
    private final ActivityLogService activityLog;

    public WorkflowController(WorkflowRepository repository, WorkflowRunRepository runs, WorkflowEngine engine,
                              TextService texts, ActivityLogService activityLog) {
        this.repository = repository;
        this.runs = runs;
        this.engine = engine;
        this.texts = texts;
        this.activityLog = activityLog;
    }

    public record WorkflowRequest(@NotBlank @Size(max = 120) String name, String trigger, Boolean enabled, String action, Boolean requireApproval) {}
    public record UpdateRequest(String name, String trigger, Boolean enabled, String action, Boolean requireApproval) {}
    public record RunRequest(String documentId) {}

    @GetMapping
    public List<WorkflowRecord> list(@RequestAttribute("nexus.workspaceId") String workspaceId) {
        return repository.findByWorkspaceIdOrderByCreatedAtDesc(workspaceId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public WorkflowRecord create(@Valid @RequestBody WorkflowRequest r, @RequestAttribute("nexus.workspaceId") String workspaceId,
                                 @RequestAttribute("nexus.displayName") String actor) {
        WorkflowRecord w = new WorkflowRecord(workspaceId, r.name().trim(),
            r.trigger() == null || r.trigger().isBlank() ? "Document uploaded" : r.trigger(), r.enabled() == null || r.enabled());
        if (r.action() != null) w.setAction(validAction(r.action()));
        if (r.requireApproval() != null) w.setRequireApproval(r.requireApproval());
        WorkflowRecord saved = repository.save(w);
        activityLog.record(workspaceId, "Workflow created", saved.getName() + " was created", "workflow", actor);
        return saved;
    }

    @PatchMapping("/{id}")
    public WorkflowRecord update(@PathVariable String id, @RequestBody UpdateRequest r,
                                 @RequestAttribute("nexus.workspaceId") String workspace,
                                 @RequestAttribute("nexus.displayName") String actor) {
        WorkflowRecord w = find(id, workspace);
        if (r.name() != null && !r.name().isBlank()) w.setName(r.name().trim());
        if (r.trigger() != null) w.setTrigger(r.trigger());
        if (r.enabled() != null) w.setEnabled(r.enabled());
        if (r.action() != null) w.setAction(validAction(r.action()));
        if (r.requireApproval() != null) w.setRequireApproval(r.requireApproval());
        WorkflowRecord saved = repository.save(w);
        activityLog.record(workspace, "Workflow updated", saved.getName() + " was " + (saved.isEnabled() ? "enabled" : "paused"), "workflow", actor);
        return saved;
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String id, @RequestAttribute("nexus.workspaceId") String workspace,
                       @RequestAttribute("nexus.displayName") String actor) {
        WorkflowRecord w = find(id, workspace);
        repository.delete(w);
        activityLog.record(workspace, "Workflow deleted", w.getName() + " was removed", "workflow", actor);
    }

    /** Manually runs a workflow against a document; processing continues in the background. */
    @PostMapping("/{id}/run")
    public WorkflowRun run(@PathVariable String id, @RequestBody RunRequest req,
                           @RequestAttribute("nexus.workspaceId") String workspace,
                           @RequestAttribute("nexus.displayName") String name,
                           @RequestAttribute("nexus.role") String role) {
        if (req.documentId() == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a document to run this workflow on");
        WorkflowRecord w = find(id, workspace);
        DocumentRecord d = texts.requireReadable(req.documentId(), workspace, name, role);
        return engine.start(w, d, name, "Run manually by " + name);
    }

    @GetMapping("/runs")
    public List<WorkflowRun> history(@RequestAttribute("nexus.workspaceId") String workspace) {
        return runs.findByWorkspaceIdOrderByStartedAtDesc(workspace, PageRequest.of(0, 25));
    }

    private WorkflowRecord find(String id, String workspace) {
        return repository.findById(id).filter(x -> workspace.equals(x.getWorkspaceId()))
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Workflow not found"));
    }

    private static String validAction(String a) {
        if (!ACTIONS.contains(a)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown AI step: " + a);
        return a;
    }
}
