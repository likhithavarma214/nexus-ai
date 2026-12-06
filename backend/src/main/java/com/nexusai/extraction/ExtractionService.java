package com.nexusai.extraction;

import com.nexusai.activity.ActivityLogService;
import com.nexusai.analysis.AnalysisService;
import com.nexusai.analysis.FieldExtractor;
import com.nexusai.document.DocumentRecord;
import java.time.Instant;
import org.springframework.stereotype.Service;

@Service
public class ExtractionService {
    private final ExtractionRepository repository;
    private final AnalysisService analysis;
    private final ActivityLogService activity;

    public ExtractionService(ExtractionRepository repository, AnalysisService analysis, ActivityLogService activity) {
        this.repository = repository;
        this.analysis = analysis;
        this.activity = activity;
    }

    /** Runs extraction and (re)stores the result as "Needs review". */
    public ExtractionRecord runFor(DocumentRecord d, String workspace, String actor) {
        FieldExtractor.Result result = analysis.extract(d);
        ExtractionRecord rec = repository.findByWorkspaceIdAndDocumentId(workspace, d.getId())
            .orElseGet(() -> new ExtractionRecord(workspace, d.getId()));
        rec.setDocumentTitle(d.getTitle());
        rec.setDocumentVersion(d.getVersionNumber());
        rec.setDocType(result.docType());
        rec.setTypeConfidence(result.typeConfidence());
        rec.setFields(result.fields());
        rec.setStatus("Needs review");
        rec.setReviewedBy(null);
        rec.setUpdatedAt(Instant.now());
        ExtractionRecord saved = repository.save(rec);
        activity.record(workspace, "Data extracted", result.fields().size() + " fields from " + d.getTitle(), "extraction", actor);
        return saved;
    }
}
