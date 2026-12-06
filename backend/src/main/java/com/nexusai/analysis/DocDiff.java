package com.nexusai.analysis;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Clause-level (line) diff with word-level highlighting for changed clauses and a key-facts summary. */
public final class DocDiff {
    private DocDiff() {}

    public record Part(String text, boolean changed) {}
    public record Change(String type, String leftText, String rightText, List<Part> leftParts, List<Part> rightParts,
                         int leftLine, int rightLine, String label) {}
    public record KeyDifference(String clause, String category, String left, String right, String kind) {}
    public record Result(int similarity, int added, int removed, int changed, int unchanged,
                         List<Change> changes, List<KeyDifference> keyDifferences) {}

    private static final int MAX_UNITS = 1800;

    static List<String> units(String text) {
        List<String> lines = new ArrayList<>();
        for (String raw : text.split("\n")) {
            String l = raw.replaceAll("\\s+", " ").trim();
            if (!l.isEmpty()) lines.add(l);
        }
        // re-join soft-wrapped lines (common in PDFs): previous has no terminal punctuation, next starts lowercase
        List<String> out = new ArrayList<>();
        for (String l : lines) {
            if (!out.isEmpty()) {
                String prev = out.get(out.size() - 1);
                if (!prev.matches(".*[.!?:;]$") && Character.isLowerCase(l.charAt(0)) && prev.length() > 40) {
                    out.set(out.size() - 1, prev + " " + l);
                    continue;
                }
            }
            out.add(l);
        }
        return out.size() > MAX_UNITS ? out.subList(0, MAX_UNITS) : out;
    }

    private static String norm(String s) {
        return s.toLowerCase().replaceAll("\\s+", " ").trim();
    }

    private static Set<String> words(String s) {
        Set<String> w = new HashSet<>();
        for (String t : s.toLowerCase().split("[^\\p{L}\\p{N}%$.,]+")) if (!t.isEmpty()) w.add(t);
        return w;
    }

    static double jaccard(String a, String b) {
        Set<String> x = words(a), y = words(b);
        if (x.isEmpty() && y.isEmpty()) return 1;
        Set<String> inter = new HashSet<>(x);
        inter.retainAll(y);
        Set<String> union = new HashSet<>(x);
        union.addAll(y);
        return (double) inter.size() / union.size();
    }

    public static Result compare(String leftText, String rightText) {
        List<String> a = units(leftText), b = units(rightText);
        int n = a.size(), m = b.size();
        int[][] lcs = new int[n + 1][m + 1];
        for (int i = n - 1; i >= 0; i--) {
            for (int j = m - 1; j >= 0; j--) {
                lcs[i][j] = norm(a.get(i)).equals(norm(b.get(j))) ? lcs[i + 1][j + 1] + 1 : Math.max(lcs[i + 1][j], lcs[i][j + 1]);
            }
        }

        // walk the table into runs of: same / (deleted+added)
        List<Change> changes = new ArrayList<>();
        int unchanged = 0, added = 0, removed = 0, changed = 0;
        double matchedWeight = 0;
        int i = 0, j = 0;
        List<int[]> delRun = new ArrayList<>(), addRun = new ArrayList<>();
        while (i < n || j < m) {
            if (i < n && j < m && norm(a.get(i)).equals(norm(b.get(j)))) {
                if (!delRun.isEmpty() || !addRun.isEmpty()) {
                    double w = flush(delRun, addRun, a, b, changes);
                    matchedWeight += w;
                    delRun.clear();
                    addRun.clear();
                }
                unchanged++;
                matchedWeight += 1;
                changes.add(new Change("same", a.get(i), b.get(j), List.of(new Part(a.get(i), false)),
                    List.of(new Part(b.get(j), false)), i + 1, j + 1, null));
                i++; j++;
            } else if (j < m && (i == n || lcs[i][j + 1] >= lcs[i + 1][j])) {
                addRun.add(new int[]{j}); j++;
            } else {
                delRun.add(new int[]{i}); i++;
            }
        }
        if (!delRun.isEmpty() || !addRun.isEmpty()) matchedWeight += flush(delRun, addRun, a, b, changes);

        for (Change c : changes) {
            switch (c.type()) {
                case "added" -> added++;
                case "removed" -> removed++;
                case "changed" -> changed++;
                default -> { }
            }
        }
        int denom = n + m;
        int similarity = denom == 0 ? 100 : (int) Math.round(100.0 * 2 * matchedWeight / denom);
        return new Result(Math.min(100, similarity), added, removed, changed, unchanged, changes, keyDifferences(changes));
    }

    /** Pairs deleted and added lines that look like edits of each other; returns the partial-match weight. */
    private static double flush(List<int[]> dels, List<int[]> adds, List<String> a, List<String> b, List<Change> out) {
        double weight = 0;
        boolean[] used = new boolean[adds.size()];
        List<Change> block = new ArrayList<>();
        List<Change> leftovers = new ArrayList<>();
        int cursor = 0;
        for (int[] d : dels) {
            String left = a.get(d[0]);
            int best = -1;
            double bestSim = 0.35;
            for (int k = cursor; k < adds.size(); k++) {
                if (used[k]) continue;
                double s = jaccard(left, b.get(adds.get(k)[0]));
                if (s > bestSim) { bestSim = s; best = k; }
            }
            if (best >= 0) {
                used[best] = true;
                cursor = best + 1;
                String right = b.get(adds.get(best)[0]);
                weight += bestSim * 0.8;
                List<Part>[] parts = wordDiff(left, right);
                String label = FieldExtractor.clauseTitle(left);
                block.add(new Change("changed", left, right, parts[0], parts[1], d[0] + 1, adds.get(best)[0] + 1, label));
            } else {
                leftovers.add(new Change("removed", left, null, List.of(new Part(left, true)), List.of(), d[0] + 1, 0,
                    FieldExtractor.clauseTitle(left)));
            }
        }
        for (int k = 0; k < adds.size(); k++) {
            if (!used[k]) {
                String right = b.get(adds.get(k)[0]);
                leftovers.add(new Change("added", null, right, List.of(), List.of(new Part(right, true)), 0,
                    adds.get(k)[0] + 1, FieldExtractor.clauseTitle(right)));
            }
        }
        out.addAll(block);
        out.addAll(leftovers);
        return weight;
    }

    @SuppressWarnings("unchecked")
    private static List<Part>[] wordDiff(String left, String right) {
        String[] x = left.split(" "), y = right.split(" ");
        int[][] t = new int[x.length + 1][y.length + 1];
        for (int i = x.length - 1; i >= 0; i--) {
            for (int j = y.length - 1; j >= 0; j--) {
                t[i][j] = x[i].equals(y[j]) ? t[i + 1][j + 1] + 1 : Math.max(t[i + 1][j], t[i][j + 1]);
            }
        }
        List<Part> lp = new ArrayList<>(), rp = new ArrayList<>();
        int i = 0, j = 0;
        while (i < x.length || j < y.length) {
            if (i < x.length && j < y.length && x[i].equals(y[j])) {
                push(lp, x[i], false); push(rp, y[j], false); i++; j++;
            } else if (j < y.length && (i == x.length || t[i][j + 1] >= t[i + 1][j])) {
                push(rp, y[j], true); j++;
            } else {
                push(lp, x[i], true); i++;
            }
        }
        return new List[]{lp, rp};
    }

    /** Appends a word, merging consecutive words with the same flag into one part. */
    private static void push(List<Part> parts, String word, boolean changed) {
        if (!parts.isEmpty() && parts.get(parts.size() - 1).changed() == changed) {
            Part last = parts.remove(parts.size() - 1);
            parts.add(new Part(last.text() + " " + word, changed));
        } else {
            parts.add(new Part(parts.isEmpty() ? word : " " + word, changed));
        }
    }

    /** Compares dates / amounts / durations / percentages inside each changed, added or removed clause. */
    private static List<KeyDifference> keyDifferences(List<Change> changes) {
        List<KeyDifference> out = new ArrayList<>();
        for (Change c : changes) {
            if (c.type().equals("same")) continue;
            String clause = c.label() != null ? c.label() : labelOf(c.leftText() != null ? c.leftText() : c.rightText());
            Map<String, List<String>> l = group(c.leftText()), r = group(c.rightText());
            Set<String> cats = new java.util.TreeSet<>(l.keySet());
            cats.addAll(r.keySet());
            for (String cat : cats) {
                List<String> lv = l.getOrDefault(cat, List.of()), rv = r.getOrDefault(cat, List.of());
                if (lv.equals(rv)) continue;
                out.add(new KeyDifference(clause, cat, lv.isEmpty() ? null : String.join(", ", lv),
                    rv.isEmpty() ? null : String.join(", ", rv), c.type()));
            }
            if (l.isEmpty() && r.isEmpty() && !c.type().equals("changed")) {
                out.add(new KeyDifference(clause, "Clause", c.leftText() == null ? null : shorten(c.leftText()),
                    c.rightText() == null ? null : shorten(c.rightText()), c.type()));
            }
        }
        return out;
    }

    private static Map<String, List<String>> group(String text) {
        Map<String, List<String>> m = new LinkedHashMap<>();
        if (text == null) return m;
        for (FieldExtractor.Fact f : FieldExtractor.facts(text)) {
            m.computeIfAbsent(f.category(), k -> new ArrayList<>()).add(f.value());
        }
        return m;
    }

    /** "Effective Date: January 15" -> "Effective Date"; otherwise a shortened line. */
    private static String labelOf(String line) {
        if (line == null) return "";
        int colon = line.indexOf(':');
        if (colon > 1 && colon <= 32 && line.substring(0, colon).split("\\s+").length <= 4) return line.substring(0, colon).trim();
        return shorten(line);
    }

    private static String shorten(String s) {
        if (s == null) return "";
        return s.length() > 70 ? s.substring(0, 70).trim() + "…" : s;
    }

    public static String describe(Result r, String leftTitle, String rightTitle) {
        StringBuilder sb = new StringBuilder();
        sb.append(leftTitle).append(" and ").append(rightTitle).append(" are ").append(r.similarity()).append("% similar. ");
        if (r.added() + r.removed() + r.changed() == 0) {
            sb.append("No differences were found.");
            return sb.toString();
        }
        sb.append(r.changed()).append(" clause(s) changed, ").append(r.added()).append(" added and ")
            .append(r.removed()).append(" removed.");
        List<KeyDifference> top = r.keyDifferences().stream().filter(k -> !"Clause".equals(k.category())).limit(6).toList();
        if (!top.isEmpty()) {
            sb.append(" Key differences: ");
            for (int i = 0; i < top.size(); i++) {
                KeyDifference k = top.get(i);
                sb.append(i > 0 ? "; " : "").append(k.clause()).append(" ").append(k.category().toLowerCase()).append(": ")
                    .append(k.left() == null ? "(none)" : k.left()).append(" → ").append(k.right() == null ? "(none)" : k.right());
            }
            sb.append('.');
        }
        return sb.toString();
    }
}
