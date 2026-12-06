package com.nexusai.dashboard;

import java.time.Instant;
import java.time.YearMonth;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RestController;

import com.nexusai.activity.ActivityRecord;
import com.nexusai.approval.ApprovalRepository;
import com.nexusai.activity.ActivityRepository;
import com.nexusai.document.DocumentRecord;
import com.nexusai.document.DocumentRepository;
import com.nexusai.workflow.WorkflowRecord;
import com.nexusai.workflow.WorkflowRepository;

@RestController
@RequestMapping("/api/v1/dashboard")
public class DashboardController {
        private static final DateTimeFormatter DAY_FORMAT = DateTimeFormatter.ISO_LOCAL_DATE;

    private final DocumentRepository documents;
    private final WorkflowRepository workflows;
    private final ActivityRepository activities;
    @Value("${nexus.storage-quota-bytes:10737418240}") private long storageQuotaBytes;

    private final ApprovalRepository approvals;

    public DashboardController(DocumentRepository documents, WorkflowRepository workflows, ActivityRepository activities, ApprovalRepository approvals) {
        this.documents = documents;
        this.workflows = workflows;
        this.activities = activities;
        this.approvals = approvals;
    }

    @GetMapping("/overview")
    public OverviewResponse overview(@RequestAttribute("nexus.workspaceId") String workspaceId) {
        List<DocumentRecord> allDocuments = documents.findByWorkspaceIdOrderByCreatedAtDesc(workspaceId);
        List<WorkflowRecord> allWorkflows = workflows.findByWorkspaceIdOrderByCreatedAtDesc(workspaceId);
        long storageUsed = allDocuments.stream().mapToLong(DocumentRecord::getSizeBytes).sum();
        long activeWorkflows = allWorkflows.stream().filter(WorkflowRecord::isEnabled).count();

        LocalDate today = LocalDate.now();
        LocalDate firstDay = today.minusDays(29);
        Map<LocalDate, Long> documentsByDay = allDocuments.stream()
            .map(DocumentRecord::getCreatedAt)
            .filter(createdAt -> createdAt != null)
            .map(createdAt -> createdAt.atZone(ZoneId.systemDefault()).toLocalDate())
            .filter(day -> !day.isBefore(firstDay) && !day.isAfter(today))
            .collect(Collectors.groupingBy(Function.identity(), Collectors.counting()));

        Map<LocalDate, Long> queriesByDay = activities
            .findByWorkspaceIdAndTypeAndCreatedAtAfter(workspaceId, "assistant", firstDay.atStartOfDay(ZoneId.systemDefault()).toInstant())
            .stream().map(a -> a.getCreatedAt().atZone(ZoneId.systemDefault()).toLocalDate())
            .collect(Collectors.groupingBy(Function.identity(), Collectors.counting()));

        List<DailyActivity> trend = new ArrayList<>();
        for (int day = 0; day < 30; day++) {
            LocalDate date = firstDay.plusDays(day);
            trend.add(new DailyActivity(date.format(DAY_FORMAT), documentsByDay.getOrDefault(date, 0L), queriesByDay.getOrDefault(date, 0L)));
        }

        List<ActivityItem> recentActivity = activities.findTop10ByWorkspaceIdOrderByCreatedAtDesc(workspaceId)
            .stream().map(ActivityItem::from).toList();
        List<DocumentSummary> recentDocuments = allDocuments.stream().limit(5).map(DocumentSummary::from).toList();

        long indexed = allDocuments.stream().filter(d -> "Indexed".equalsIgnoreCase(d.getStatus())).count();
        long processing = allDocuments.stream().filter(d -> "Processing".equalsIgnoreCase(d.getStatus()) || "Queued".equalsIgnoreCase(d.getStatus())).count();
        long review = allDocuments.stream().filter(d -> "Review".equalsIgnoreCase(d.getStatus())).count();

        // AI usage is counted from persisted assistant activity; pending approvals come from the approvals collection.
        long aiQueries = activities.countByWorkspaceIdAndTypeAndCreatedAtAfter(workspaceId, "assistant", YearMonth.now().atDay(1).atStartOfDay(ZoneId.systemDefault()).toInstant());
        long pendingApprovals = approvals.countByWorkspaceIdAndStatus(workspaceId, "Pending");
        return new OverviewResponse(allDocuments.size(), indexed, processing, review,
            allWorkflows.size(), activeWorkflows, pendingApprovals, aiQueries, storageUsed, storageQuotaBytes,
            recentDocuments, recentActivity, trend, Instant.now());
    }

    public record OverviewResponse(long totalDocuments, long indexedDocuments, long processingDocuments,
        long reviewDocuments, long totalWorkflows, long activeWorkflows, long pendingApprovals,
        long aiQueriesThisMonth, long storageBytesUsed, long storageQuotaBytes,
        List<DocumentSummary> recentDocuments, List<ActivityItem> recentActivities,
        List<DailyActivity> documentActivity, Instant generatedAt) {}

    public record DocumentSummary(String id, String title, String fileType, long sizeBytes, String status, String ownerName, Instant createdAt) {
        static DocumentSummary from(DocumentRecord document) {
            return new DocumentSummary(document.getId(), document.getTitle(), document.getFileType(), document.getSizeBytes(), document.getStatus(), document.getOwnerName(), document.getCreatedAt());
        }
    }

    public record ActivityItem(String id, String title, String detail, String type, String actor, Instant createdAt) {
        static ActivityItem from(ActivityRecord activity) {
            return new ActivityItem(activity.getId(), activity.getTitle(), activity.getDetail(), activity.getType(),
                activity.getActor() == null ? "System" : activity.getActor(), activity.getCreatedAt());
        }
    }

    public record DailyActivity(String date, long documentsProcessed, long aiQueries) {}
}
