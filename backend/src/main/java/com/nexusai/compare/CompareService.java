package com.nexusai.compare;

import com.nexusai.activity.ActivityLogService;
import com.nexusai.ai.LlmClient;
import com.nexusai.analysis.DocDiff;
import com.nexusai.common.TextService;
import com.nexusai.document.DocumentRecord;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CompareService {
    private final TextService texts;
    private final LlmClient llm;
    private final ActivityLogService activity;

    public CompareService(TextService texts, LlmClient llm, ActivityLogService activity) {
        this.texts = texts;
        this.llm = llm;
        this.activity = activity;
    }

    /** Compares two readable documents; with {@code withAi} the summary is written by the model when it is available. */
    public Map<String, Object> run(String leftId, String rightId, String workspace, String name, String role, boolean withAi) {
        if (leftId == null || rightId == null || leftId.equals(rightId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose two different documents to compare");
        }
        DocumentRecord left = texts.requireReadable(leftId, workspace, name, role);
        DocumentRecord right = texts.requireReadable(rightId, workspace, name, role);
        String lt = texts.text(left), rt = texts.text(right);
        if (lt.isBlank() || rt.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                "One of the documents has no readable text (scanned images need OCR, which is not enabled).");
        }
        DocDiff.Result diff = DocDiff.compare(lt, rt);
        String summary = DocDiff.describe(diff, left.getTitle(), right.getTitle());
        String mode = "rule-based";
        if (withAi && llm.configured() && !diff.keyDifferences().isEmpty()) {
            try {
                StringBuilder facts = new StringBuilder();
                diff.keyDifferences().stream().limit(14).forEach(k -> facts.append("- ").append(k.clause()).append(" / ")
                    .append(k.category()).append(": ").append(k.left() == null ? "(none)" : k.left()).append(" -> ")
                    .append(k.right() == null ? "(none)" : k.right()).append('\n'));
                summary = llm.complete(
                    "You compare two versions of a business document. Using ONLY the listed differences, write a 3-5 sentence summary "
                        + "of what changed and why it might matter. Do not invent facts.",
                    "Document A: " + left.getTitle() + "\nDocument B: " + right.getTitle() + "\nSimilarity: " + diff.similarity()
                        + "%\nDifferences:\n" + facts, 260);
                mode = "ai";
            } catch (LlmClient.LlmException ignored) {
                // keep the rule-based summary
            }
        }
        activity.record(workspace, "Documents compared", left.getTitle() + " vs " + right.getTitle(), "compare", name);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("left", docInfo(left));
        out.put("right", docInfo(right));
        out.put("similarity", diff.similarity());
        out.put("added", diff.added());
        out.put("removed", diff.removed());
        out.put("changed", diff.changed());
        out.put("unchanged", diff.unchanged());
        out.put("changes", diff.changes());
        out.put("keyDifferences", diff.keyDifferences());
        out.put("summary", summary);
        out.put("summaryMode", mode);
        return out;
    }

    private static Map<String, Object> docInfo(DocumentRecord d) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", d.getId());
        m.put("title", d.getTitle());
        m.put("version", d.getVersionNumber());
        m.put("fileType", d.getFileType());
        return m;
    }
}
