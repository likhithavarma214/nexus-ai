package com.nexusai.extraction;

import com.nexusai.analysis.FieldExtractor;
import java.time.Instant;
import java.util.List;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

@Document(collection = "extractions")
@CompoundIndex(name = "workspace_doc_idx", def = "{'workspaceId':1,'documentId':1}", unique = true)
public class ExtractionRecord {
    @Id private String id;
    private String workspaceId;
    private String documentId;
    private String documentTitle;
    private int documentVersion;
    private String docType;
    private double typeConfidence;
    private List<FieldExtractor.Field> fields;
    private String status; // "Needs review" | "Verified"
    private String reviewedBy;
    private Instant updatedAt;

    public ExtractionRecord() {}

    public ExtractionRecord(String workspaceId, String documentId) {
        this.workspaceId = workspaceId;
        this.documentId = documentId;
    }

    public String getId() { return id; }
    public String getWorkspaceId() { return workspaceId; }
    public String getDocumentId() { return documentId; }
    public String getDocumentTitle() { return documentTitle; }
    public int getDocumentVersion() { return documentVersion; }
    public String getDocType() { return docType; }
    public double getTypeConfidence() { return typeConfidence; }
    public List<FieldExtractor.Field> getFields() { return fields; }
    public String getStatus() { return status; }
    public String getReviewedBy() { return reviewedBy; }
    public Instant getUpdatedAt() { return updatedAt; }

    public void setDocumentTitle(String v) { documentTitle = v; }
    public void setDocumentVersion(int v) { documentVersion = v; }
    public void setDocType(String v) { docType = v; }
    public void setTypeConfidence(double v) { typeConfidence = v; }
    public void setFields(List<FieldExtractor.Field> v) { fields = v; }
    public void setStatus(String v) { status = v; }
    public void setReviewedBy(String v) { reviewedBy = v; }
    public void setUpdatedAt(Instant v) { updatedAt = v; }
}
