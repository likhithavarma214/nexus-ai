package com.nexusai.dashboard;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;

import com.nexusai.activity.ActivityRepository;
import com.nexusai.document.DocumentRecord;
import com.nexusai.document.DocumentRepository;
import com.nexusai.workflow.WorkflowRecord;
import com.nexusai.workflow.WorkflowRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class DashboardControllerTest {
    @Mock private DocumentRepository documents;
    @Mock private WorkflowRepository workflows;
    @Mock private ActivityRepository activities;
    @Mock private com.nexusai.approval.ApprovalRepository approvals;
    private DashboardController controller;

    @BeforeEach
    void setUp() {
        controller = new DashboardController(documents, workflows, activities, approvals);
        ReflectionTestUtils.setField(controller, "storageQuotaBytes", 10_000L);
    }

    @Test
    void overviewAggregatesPersistedWorkspaceRecords() {
        DocumentRecord indexed = new DocumentRecord("demo-workspace", "policy.pdf", "PDF", 100, "Indexed", "Owner", "private-key");
        DocumentRecord processing = new DocumentRecord("demo-workspace", "invoice.xlsx", "XLSX", 200, "Processing", "Owner", "private-key-2");
        WorkflowRecord active = new WorkflowRecord("demo-workspace", "Review", "Upload", true);
        WorkflowRecord paused = new WorkflowRecord("demo-workspace", "Reminder", "Schedule", false);
        when(documents.findByWorkspaceIdOrderByCreatedAtDesc("demo-workspace")).thenReturn(List.of(indexed, processing));
        when(workflows.findByWorkspaceIdOrderByCreatedAtDesc("demo-workspace")).thenReturn(List.of(active, paused));
        when(activities.findTop10ByWorkspaceIdOrderByCreatedAtDesc("demo-workspace")).thenReturn(List.of());

        DashboardController.OverviewResponse response = controller.overview("demo-workspace");

        assertEquals(2, response.totalDocuments());
        assertEquals(1, response.indexedDocuments());
        assertEquals(1, response.processingDocuments());
        assertEquals(2, response.totalWorkflows());
        assertEquals(1, response.activeWorkflows());
        assertEquals(300, response.storageBytesUsed());
        assertEquals(10_000, response.storageQuotaBytes());
        assertEquals(0, response.pendingApprovals());
        assertEquals(0, response.aiQueriesThisMonth());
        assertEquals(2, response.recentDocuments().size());
        assertEquals(30, response.documentActivity().size());
    }
}
