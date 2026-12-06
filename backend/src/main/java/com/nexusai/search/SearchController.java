package com.nexusai.search;

import com.nexusai.common.TextService;
import com.nexusai.document.DocumentRecord;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/search")
public class SearchController {
    private final TextService texts;

    public SearchController(TextService texts) {
        this.texts = texts;
    }

    /** score is relevance as a percentage of the best hit; terms are the query words for highlighting. */
    public record SearchResult(String documentId, String title, String fileType, String status, String excerpt,
                               int score, int versionNumber, List<String> terms) {}

    @GetMapping
    public List<SearchResult> search(
        @RequestParam String q,
        @RequestParam(required = false) String type,
        @RequestAttribute("nexus.workspaceId") String workspace,
        @RequestAttribute("nexus.displayName") String name,
        @RequestAttribute("nexus.role") String role
    ) {
        String query = q == null ? "" : q.trim();
        if (query.length() < 2 || query.length() > 160) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Search query must be between 2 and 160 characters");
        }
        List<String> terms = TextService.terms(query);
        if (terms.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter at least one searchable word");
        }
        List<DocumentRecord> pool = texts.readable(workspace, name, role).stream()
            .filter(d -> type == null || type.isBlank() || "All".equalsIgnoreCase(type) || d.getFileType().equalsIgnoreCase(type))
            .toList();

        List<TextService.Passage> hits = texts.retrieve(query, pool, 60);
        Map<String, TextService.Passage> best = new LinkedHashMap<>();
        for (TextService.Passage p : hits) best.putIfAbsent(p.doc().getId(), p); // hits are score-ordered
        double top = best.values().stream().mapToDouble(TextService.Passage::score).max().orElse(1);

        List<SearchResult> out = new ArrayList<>();
        for (TextService.Passage p : best.values()) {
            DocumentRecord d = p.doc();
            String excerpt = p.text().replaceAll("\\s+", " ").trim();
            if (excerpt.length() > 420) excerpt = excerpt.substring(0, 420) + "…";
            out.add(new SearchResult(d.getId(), d.getTitle(), d.getFileType(), d.getStatus(), excerpt,
                Math.max(1, (int) Math.round(100 * p.score() / top)), d.getVersionNumber(), terms));
            if (out.size() == 25) break;
        }
        return out;
    }
}
