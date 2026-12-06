package com.nexusai.extraction;

import com.nexusai.activity.ActivityLogService;
import com.nexusai.analysis.FieldExtractor;
import com.nexusai.common.TextService;
import com.nexusai.document.DocumentRecord;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/extraction")
public class ExtractionController {
    private final ExtractionRepository repository;
    private final ExtractionService service;
    private final TextService texts;
    private final ActivityLogService activity;

    public ExtractionController(ExtractionRepository repository, ExtractionService service, TextService texts, ActivityLogService activity) {
        this.repository = repository;
        this.service = service;
        this.texts = texts;
        this.activity = activity;
    }

    public record RunRequest(String documentId) {}
    public record FieldInput(String key, String label, String value, Double confidence, String source) {}
    public record SaveRequest(List<FieldInput> fields, String status) {}

    @GetMapping
    public List<ExtractionRecord> list(@RequestAttribute("nexus.workspaceId") String workspace,
                                       @RequestAttribute("nexus.displayName") String name,
                                       @RequestAttribute("nexus.role") String role) {
        Set<String> visible = new HashSet<>();
        texts.readable(workspace, name, role).forEach(d -> visible.add(d.getId()));
        return repository.findByWorkspaceIdOrderByUpdatedAtDesc(workspace).stream()
            .filter(r -> visible.contains(r.getDocumentId())).toList();
    }

    @PostMapping("/run")
    public ExtractionRecord run(@RequestBody RunRequest req,
                                @RequestAttribute("nexus.workspaceId") String workspace,
                                @RequestAttribute("nexus.displayName") String name,
                                @RequestAttribute("nexus.role") String role) {
        if (req.documentId() == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "documentId is required");
        DocumentRecord d = texts.requireReadable(req.documentId(), workspace, name, role);
        if (texts.text(d).isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                "No readable text in this file. Scanned images need OCR, which is not enabled in this build.");
        }
        return service.runFor(d, workspace, name);
    }

    @PutMapping("/{id}")
    public ExtractionRecord save(@PathVariable String id, @RequestBody SaveRequest req,
                                 @RequestAttribute("nexus.workspaceId") String workspace,
                                 @RequestAttribute("nexus.displayName") String name) {
        ExtractionRecord rec = repository.findById(id).filter(r -> workspace.equals(r.getWorkspaceId()))
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Extraction not found"));
        if (req.fields() == null || req.fields().size() > 80) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "fields are required (max 80)");
        }
        List<FieldExtractor.Field> fields = new ArrayList<>();
        for (FieldInput f : req.fields()) {
            if (f.label() == null || f.label().isBlank() || f.value() == null) continue;
            String key = f.key() == null || f.key().isBlank() ? f.label().toLowerCase().replaceAll("[^a-z0-9]+", "_") : f.key();
            fields.add(new FieldExtractor.Field(key, trim(f.label(), 60), trim(f.value(), 400),
                f.confidence() == null ? 1.0 : f.confidence(), f.source() == null ? "" : trim(f.source(), 200)));
        }
        boolean verified = "Verified".equals(req.status());
        rec.setFields(fields);
        rec.setStatus(verified ? "Verified" : "Needs review");
        rec.setReviewedBy(verified ? name : null);
        rec.setUpdatedAt(Instant.now());
        ExtractionRecord saved = repository.save(rec);
        activity.record(workspace, verified ? "Extraction verified" : "Extraction edited", rec.getDocumentTitle(), "extraction", name);
        return saved;
    }

    private static String trim(String s, int max) {
        return s.length() > max ? s.substring(0, max) : s;
    }
}
