package com.nexusai.mcp;

import com.nexusai.analysis.AnalysisService;
import com.nexusai.approval.ApprovalRecord;
import com.nexusai.approval.ApprovalRepository;
import com.nexusai.common.TextService;
import com.nexusai.compare.CompareService;
import com.nexusai.document.DocumentRecord;
import com.nexusai.extraction.ExtractionRecord;
import com.nexusai.extraction.ExtractionService;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/** The tool catalogue exposed over MCP (and the integrations "try it" panel). Every call is scoped to the caller. */
@Service
public class ToolService {
    public record Caller(String workspaceId, String name, String role) {}
    public record ToolDef(String name, String description, Map<String, Object> inputSchema) {}

    private final TextService texts;
    private final AnalysisService analysis;
    private final ExtractionService extraction;
    private final CompareService compare;
    private final ApprovalRepository approvals;

    public ToolService(TextService texts, AnalysisService analysis, ExtractionService extraction,
                       CompareService compare, ApprovalRepository approvals) {
        this.texts = texts;
        this.analysis = analysis;
        this.extraction = extraction;
        this.compare = compare;
        this.approvals = approvals;
    }

    private static Map<String, Object> schema(Map<String, String> props, List<String> required) {
        Map<String, Object> p = new LinkedHashMap<>();
        props.forEach((k, desc) -> p.put(k, Map.of("type", "string", "description", desc)));
        return Map.of("type", "object", "properties", p, "required", required);
    }

    public List<ToolDef> tools() {
        return List.of(
            new ToolDef("search_documents", "Search workspace documents and return the most relevant passages.",
                schema(Map.of("query", "Keywords or a natural-language question"), List.of("query"))),
            new ToolDef("get_document_metadata", "Retrieve title, type, size, status, owner, version and access level for a document.",
                schema(Map.of("documentId", "Document id"), List.of("documentId"))),
            new ToolDef("extract_document_data", "Extract structured fields (dates, amounts, parties, labelled values) from a document.",
                schema(Map.of("documentId", "Document id"), List.of("documentId"))),
            new ToolDef("compare_documents", "Compare two documents clause by clause and list key differences.",
                schema(Map.of("leftId", "First document id", "rightId", "Second document id"), List.of("leftId", "rightId"))),
            new ToolDef("generate_document_summary", "Generate a short summary of a document.",
                schema(Map.of("documentId", "Document id"), List.of("documentId"))),
            new ToolDef("create_approval_request", "Create a human approval request that appears in the Overview approvals queue.",
                schema(Map.of("documentId", "Document id", "title", "Short request title", "summary", "What the reviewer should check"), List.of("documentId", "title")))
        );
    }

    public Object call(String tool, Map<String, Object> args, Caller who) {
        if (args == null) args = Map.of();
        switch (tool) {
            case "search_documents": {
                String q = str(args, "query");
                List<Map<String, Object>> out = new ArrayList<>();
                for (TextService.Passage p : texts.retrieve(q, texts.readable(who.workspaceId(), who.name(), who.role()), 5)) {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("documentId", p.doc().getId());
                    m.put("title", p.doc().getTitle());
                    m.put("excerpt", p.text().length() > 400 ? p.text().substring(0, 400) + "…" : p.text());
                    m.put("score", Math.round(p.score() * 100.0) / 100.0);
                    out.add(m);
                }
                return Map.of("results", out);
            }
            case "get_document_metadata": {
                DocumentRecord d = doc(args, "documentId", who);
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("id", d.getId());
                m.put("title", d.getTitle());
                m.put("fileType", d.getFileType());
                m.put("sizeBytes", d.getSizeBytes());
                m.put("status", d.getStatus());
                m.put("owner", d.getOwnerName());
                m.put("version", d.getVersionNumber());
                m.put("accessLevel", d.getAccessLevel());
                m.put("createdAt", String.valueOf(d.getCreatedAt()));
                return m;
            }
            case "extract_document_data": {
                ExtractionRecord r = extraction.runFor(doc(args, "documentId", who), who.workspaceId(), who.name() + " (MCP)");
                return Map.of("documentType", r.getDocType(), "fields", r.getFields(), "status", r.getStatus());
            }
            case "compare_documents":
                return compare.run(str(args, "leftId"), str(args, "rightId"), who.workspaceId(), who.name(), who.role(), false);
            case "generate_document_summary": {
                AnalysisService.Summary s = analysis.summarize(doc(args, "documentId", who));
                return Map.of("summary", s.summary(), "mode", s.mode());
            }
            case "create_approval_request": {
                DocumentRecord d = doc(args, "documentId", who);
                ApprovalRecord a = approvals.save(new ApprovalRecord(who.workspaceId(), str(args, "title"),
                    args.get("summary") == null ? "" : String.valueOf(args.get("summary")), "MCP tool", null, d.getId(), d.getTitle(), who.name()));
                return Map.of("approvalId", a.getId(), "status", a.getStatus());
            }
            default:
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown tool: " + tool);
        }
    }

    private DocumentRecord doc(Map<String, Object> args, String key, Caller who) {
        return texts.requireReadable(str(args, key), who.workspaceId(), who.name(), who.role());
    }

    private static String str(Map<String, Object> args, String key) {
        Object v = args.get(key);
        if (v == null || String.valueOf(v).isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Missing required argument: " + key);
        }
        return String.valueOf(v).trim();
    }
}
