package com.nexusai.workflow;

import com.nexusai.activity.ActivityLogService;
import com.nexusai.analysis.AnalysisService;
import com.nexusai.analysis.FieldExtractor;
import com.nexusai.approval.ApprovalRecord;
import com.nexusai.approval.ApprovalRepository;
import com.nexusai.document.DocumentRecord;
import com.nexusai.extraction.ExtractionRecord;
import com.nexusai.extraction.ExtractionService;
import com.nexusai.integration.NotificationService;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Executes the Trigger -> AI processing -> Condition -> Human approval -> Notification pipeline.
 * Runs happen on a small background pool and are persisted step by step, so the UI can poll them.
 */
@Service
public class WorkflowEngine {
    private static final Logger log = LoggerFactory.getLogger(WorkflowEngine.class);
    private static final double LOW_CONFIDENCE = 0.75;

    private final WorkflowRepository workflows;
    private final WorkflowRunRepository runs;
    private final ApprovalRepository approvals;
    private final AnalysisService analysis;
    private final ExtractionService extraction;
    private final NotificationService notifications;
    private final ActivityLogService activity;
    private final ExecutorService pool = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "workflow-run");
        t.setDaemon(true);
        return t;
    });

    public WorkflowEngine(WorkflowRepository workflows, WorkflowRunRepository runs, ApprovalRepository approvals,
                          AnalysisService analysis, ExtractionService extraction, NotificationService notifications,
                          ActivityLogService activity) {
        this.workflows = workflows;
        this.runs = runs;
        this.approvals = approvals;
        this.analysis = analysis;
        this.extraction = extraction;
        this.notifications = notifications;
        this.activity = activity;
    }

    /** Creates the run record immediately and processes it in the background. */
    public WorkflowRun start(WorkflowRecord w, DocumentRecord d, String triggeredBy, String triggerLabel) {
        WorkflowRun run = new WorkflowRun(w.getWorkspaceId(), w.getId(), w.getName(), d.getId(), d.getTitle(), triggeredBy);
        run.addStep("Trigger", "done", triggerLabel);
        run = runs.save(run);
        w.markRun();
        workflows.save(w);
        WorkflowRun saved = run;
        pool.submit(() -> {
            try {
                process(w, d, saved);
            } catch (Exception e) {
                log.warn("Workflow run failed", e);
                saved.addStep("Error", "failed", String.valueOf(e.getMessage()));
                saved.finish("Failed");
                runs.save(saved);
            }
        });
        return run;
    }

    /** Fires every enabled "document uploaded" workflow for a new document. */
    public void onUpload(String workspaceId, DocumentRecord d, String actor) {
        List<WorkflowRecord> matching = workflows.findByWorkspaceIdOrderByCreatedAtDesc(workspaceId).stream()
            .filter(w -> w.isEnabled() && w.getTrigger() != null && w.getTrigger().toLowerCase().contains("uploaded")).toList();
        for (WorkflowRecord w : matching) start(w, d, actor, "Document uploaded: " + d.getTitle());
    }

    private void process(WorkflowRecord w, DocumentRecord d, WorkflowRun run) {
        String summary;
        boolean lowConfidence = false;
        switch (w.getAction() == null ? "Extract data" : w.getAction()) {
            case "Summarize" -> {
                AnalysisService.Summary s = analysis.summarize(d);
                summary = s.summary();
                run.addStep("AI processing", "done", "Summarized document (" + s.mode() + ")");
            }
            case "Classify" -> {
                summary = "Classified as " + analysis.classify(d);
                run.addStep("AI processing", "done", summary);
            }
            default -> {
                ExtractionRecord rec = extraction.runFor(d, w.getWorkspaceId(), "Workflow: " + w.getName());
                long low = rec.getFields().stream().filter(f -> f.confidence() < LOW_CONFIDENCE).count();
                lowConfidence = low > 0;
                summary = rec.getDocType() + " – " + rec.getFields().size() + " fields extracted"
                    + (low > 0 ? ", " + low + " with low confidence" : "") + ". "
                    + rec.getFields().stream().limit(5).map(FieldExtractor.Field::label).reduce((a, b) -> a + ", " + b).orElse("");
                run.addStep("AI processing", "done", rec.getFields().size() + " fields extracted as " + rec.getDocType());
            }
        }
        boolean needsApproval = w.isRequireApproval() || lowConfidence;
        run.addStep("Condition", "done", needsApproval
            ? (w.isRequireApproval() ? "Approval is required by this workflow" : "Low-confidence fields need a reviewer")
            : "No approval needed");
        if (needsApproval) {
            ApprovalRecord a = approvals.save(new ApprovalRecord(w.getWorkspaceId(),
                "Review: " + d.getTitle(), summary, w.getName(), run.getId(), d.getId(), d.getTitle(), run.getTriggeredBy()));
            run.addStep("Human approval", "pending", "Waiting for a reviewer (approval " + a.getId().substring(Math.max(0, a.getId().length() - 6)) + ")");
            run.finish("Awaiting approval");
            runs.save(run);
            activity.record(w.getWorkspaceId(), "Approval requested", d.getTitle() + " – " + w.getName(), "workflow", run.getTriggeredBy());
            notifications.notifySlack(w.getWorkspaceId(), ":inbox_tray: Approval needed: *" + d.getTitle() + "* (" + w.getName() + ")");
        } else {
            boolean slack = notifications.notifySlack(w.getWorkspaceId(), ":white_check_mark: Workflow *" + w.getName() + "* completed for " + d.getTitle());
            run.addStep("Notification", "done", slack ? "Posted to Slack" : "Recorded in the activity log");
            run.finish("Completed");
            runs.save(run);
            activity.record(w.getWorkspaceId(), "Workflow completed", w.getName() + " – " + d.getTitle(), "workflow", run.getTriggeredBy());
        }
    }

    /** Called when a reviewer decides an approval; completes the run. */
    public void onDecision(ApprovalRecord a, boolean approved) {
        if (a.getWorkflowRunId() == null) return;
        runs.findById(a.getWorkflowRunId()).ifPresent(run -> {
            run.addStep("Human approval", approved ? "done" : "rejected",
                (approved ? "Approved" : "Rejected") + " by " + a.getDecidedBy() + (a.getComment() == null || a.getComment().isBlank() ? "" : ": " + a.getComment()));
            boolean slack = notifications.notifySlack(run.getWorkspaceId(),
                (approved ? ":white_check_mark: Approved: " : ":x: Rejected: ") + "*" + a.getDocumentTitle() + "* by " + a.getDecidedBy());
            run.addStep("Notification", "done", slack ? "Posted to Slack" : "Recorded in the activity log");
            run.finish(approved ? "Completed" : "Rejected");
            runs.save(run);
        });
    }
}
