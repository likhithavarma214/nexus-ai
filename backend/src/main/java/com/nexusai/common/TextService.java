package com.nexusai.common;

import com.nexusai.document.DocumentRecord;
import com.nexusai.document.DocumentRepository;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.tika.Tika;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/**
 * Text extraction (cached per stored file) and passage-level retrieval.
 * Retrieval is lexical BM25 over ~700 character passages, so the assistant only
 * sends the few passages that matter to the model instead of whole documents.
 */
@Service
public class TextService {
    private static final Set<String> STOP = Set.of("the", "and", "for", "are", "was", "were", "with", "that", "this",
        "what", "which", "who", "whom", "when", "where", "how", "does", "did", "has", "have", "had", "from", "into",
        "about", "there", "their", "them", "then", "than", "can", "could", "would", "should", "you", "your", "any",
        "all", "our", "out", "not", "but", "its", "it's", "is", "in", "of", "to", "a", "an", "on", "or", "be", "by",
        "me", "my", "tell", "show", "give", "find", "list", "please", "explain", "summarize", "summary");

    private final DocumentRepository documents;
    private final Tika tika = new Tika();
    private final Map<String, String> cache = Collections.synchronizedMap(new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, String> eldest) {
            return size() > 300;
        }
    });

    @Value("${nexus.upload-dir}")
    private String uploadDir;

    public TextService(DocumentRepository documents) {
        this.documents = documents;
        tika.setMaxStringLength(400_000);
    }

    public record Passage(DocumentRecord doc, int index, String text, double score) {}

    /** Plain text of the current version of a document ("" when unreadable). */
    public String text(DocumentRecord d) {
        String key = d.getStorageKey();
        if (key == null) return "";
        String cached = cache.get(key);
        if (cached != null) return cached;
        try {
            Path root = Path.of(uploadDir).toAbsolutePath().normalize();
            Path file = root.resolve(key).normalize();
            if (!file.startsWith(root) || !Files.exists(file)) return "";
            String text;
            try (InputStream in = Files.newInputStream(file)) {
                text = tika.parseToString(in);
            }
            text = text == null ? "" : text.replace("\r\n", "\n").replace('\r', '\n').replace(' ', ' ').trim();
            cache.put(key, text);
            return text;
        } catch (Exception e) {
            return "";
        }
    }

    public DocumentRecord requireReadable(String id, String workspace, String name, String role) {
        return documents.findById(id)
            .filter(d -> workspace.equals(d.getWorkspaceId()) && DocAccess.canRead(d, name, role))
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Document not found"));
    }

    public List<DocumentRecord> readable(String workspace, String name, String role) {
        return documents.findByWorkspaceIdOrderByCreatedAtDesc(workspace).stream()
            .filter(d -> DocAccess.canRead(d, name, role)).toList();
    }

    public static List<String> terms(String query) {
        List<String> out = new ArrayList<>();
        for (String t : query.toLowerCase().split("[^\\p{L}\\p{N}]+")) {
            if (t.length() > 1 && !STOP.contains(t) && !out.contains(t)) out.add(t);
        }
        return out;
    }

    private static String stem(String t) {
        if (t.length() > 5 && t.endsWith("ing")) return t.substring(0, t.length() - 3);
        if (t.length() > 4 && t.endsWith("ed")) return t.substring(0, t.length() - 2);
        if (t.length() > 4 && t.endsWith("es")) return t.substring(0, t.length() - 2);
        if (t.length() > 3 && t.endsWith("s")) return t.substring(0, t.length() - 1);
        return t;
    }

    /** Splits text into passages of roughly {@code target} characters on line boundaries. */
    public static List<String> chunk(String text, int target) {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String line : text.split("\n")) {
            String l = line.strip();
            if (l.isEmpty()) {
                if (cur.length() >= target / 2) flush(out, cur);
                continue;
            }
            // very long single lines (e.g. flattened PDFs) are split on sentence ends
            if (l.length() > target * 1.5) {
                for (String s : l.split("(?<=[.!?])\\s+")) append(out, cur, s, target);
            } else {
                append(out, cur, l, target);
            }
        }
        flush(out, cur);
        return out;
    }

    private static void append(List<String> out, StringBuilder cur, String piece, int target) {
        if (cur.length() + piece.length() > target && cur.length() > 0) flush(out, cur);
        if (cur.length() > 0) cur.append('\n');
        cur.append(piece);
    }

    private static void flush(List<String> out, StringBuilder cur) {
        if (cur.length() > 0) out.add(cur.toString());
        cur.setLength(0);
    }

    private static List<String> tokens(String s) {
        List<String> out = new ArrayList<>();
        for (String t : s.toLowerCase().split("[^\\p{L}\\p{N}]+")) if (!t.isEmpty()) out.add(stem(t));
        return out;
    }

    /** BM25 ranking of passages across the given documents. */
    public List<Passage> retrieve(String query, List<DocumentRecord> docs, int limit) {
        List<String> qTerms = terms(query).stream().map(TextService::stem).distinct().toList();
        if (qTerms.isEmpty()) return List.of();

        record Cand(DocumentRecord doc, int index, String text, List<String> toks) {}
        List<Cand> cands = new ArrayList<>();
        for (DocumentRecord d : docs) {
            List<String> chunks = chunk(text(d), 700);
            for (int i = 0; i < chunks.size(); i++) {
                cands.add(new Cand(d, i, chunks.get(i), tokens(chunks.get(i) + " " + (i == 0 ? d.getTitle() : ""))));
            }
        }
        if (cands.isEmpty()) return List.of();

        double avgLen = cands.stream().mapToInt(c -> c.toks().size()).average().orElse(1);
        Map<String, Integer> df = new HashMap<>();
        for (String q : qTerms) {
            df.put(q, (int) cands.stream().filter(c -> c.toks().contains(q)).count());
        }
        int n = cands.size();
        List<Passage> scored = new ArrayList<>();
        for (Cand c : cands) {
            double score = 0;
            int matched = 0;
            for (String q : qTerms) {
                int tf = Collections.frequency(c.toks(), q);
                if (tf == 0) continue;
                matched++;
                double idf = Math.log(1 + (n - df.get(q) + 0.5) / (df.get(q) + 0.5));
                score += idf * (tf * 2.5) / (tf + 1.5 * (0.25 + 0.75 * c.toks().size() / avgLen));
            }
            if (matched == 0) continue;
            score *= 1 + 0.25 * (matched - 1); // reward passages covering several query terms
            if (c.doc().getTitle().toLowerCase().contains(String.join(" ", qTerms))) score *= 1.2;
            scored.add(new Passage(c.doc(), c.index(), c.text(), score));
        }
        scored.sort(Comparator.comparingDouble(Passage::score).reversed());
        return scored.size() > limit ? new ArrayList<>(scored.subList(0, limit)) : scored;
    }
}
