package com.nexusai.analysis;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Rule-based structured extraction: labelled "Key: value" lines plus typed facts
 * (money, dates, durations, percentages, emails, phones, parties). Every field
 * carries a confidence score so the review UI can flag weak values.
 */
public final class FieldExtractor {
    private FieldExtractor() {}

    public record Field(String key, String label, String value, double confidence, String source) {}
    public record Fact(String category, String value, int start) {}
    public record Result(String docType, double typeConfidence, List<Field> fields) {}

    private static final String MONTHS = "(?:Jan(?:uary)?|Feb(?:ruary)?|Mar(?:ch)?|Apr(?:il)?|May|Jun(?:e)?|Jul(?:y)?|Aug(?:ust)?|Sep(?:t(?:ember)?)?|Oct(?:ober)?|Nov(?:ember)?|Dec(?:ember)?)";
    private static final Pattern MONEY = Pattern.compile("(?:USD|EUR|GBP|INR|Rs\\.?|[$€£₹])\\s?\\d[\\d,]*(?:\\.\\d{1,2})?(?:\\s?(?:million|thousand|[MK]))?", Pattern.CASE_INSENSITIVE);
    private static final Pattern DATE = Pattern.compile("\\b(?:" + MONTHS + "\\.?\\s+\\d{1,2}(?:st|nd|rd|th)?,?\\s+\\d{4}|\\d{1,2}\\s+" + MONTHS + "\\.?,?\\s+\\d{4}|\\d{4}-\\d{2}-\\d{2}|\\d{1,2}/\\d{1,2}/\\d{2,4})\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern DURATION = Pattern.compile("\\b\\d+(?:\\s|-)(?:business\\s)?(?:day|week|month|year)s?\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern PERCENT = Pattern.compile("\\b\\d+(?:\\.\\d+)?\\s?%");
    private static final Pattern EMAIL = Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");
    private static final Pattern PHONE = Pattern.compile("(?<![\\w.])(?:\\+\\d{1,3}[ -]?)?(?:\\(\\d{3}\\)|\\d{3})[ -]\\d{3}[ -]\\d{4}(?!\\d)");
    private static final Pattern LABELLED = Pattern.compile("^\\s*([A-Za-z][A-Za-z0-9 #/()%&.'-]{1,38}?)\\s*:\\s+(\\S.{0,180})$");
    private static final Pattern CLAUSE_TITLE = Pattern.compile("^\\s*(?:\\d+(?:\\.\\d+)*[.)]?|[A-Z]\\.|Section\\s+\\d+[.:]?)\\s*([A-Z][A-Za-z&/ -]{2,30})[.:]");
    private static final Pattern PARTIES = Pattern.compile("[Bb]etween\\s+(.{3,80}?)\\s*\\([^)]*\\)\\s+and\\s+(.{3,80}?)\\s*\\(");

    /** Typed facts found in one line or paragraph, in order of appearance. */
    public static List<Fact> facts(String text) {
        List<Fact> out = new ArrayList<>();
        collect(out, "Date", DATE, text);
        collect(out, "Amount", MONEY, text);
        collect(out, "Duration", DURATION, text);
        collect(out, "Percentage", PERCENT, text);
        out.sort((a, b) -> Integer.compare(a.start(), b.start()));
        return out;
    }

    private static void collect(List<Fact> out, String category, Pattern p, String text) {
        Matcher m = p.matcher(text);
        while (m.find()) out.add(new Fact(category, m.group().trim(), m.start()));
    }

    public static Result extract(String text, String title) {
        Map<String, Field> fields = new LinkedHashMap<>();
        String[] lines = text.split("\n");

        // 1) explicit "Label: value" lines are the most reliable signal
        for (String raw : lines) {
            String line = raw.strip();
            Matcher m = LABELLED.matcher(line);
            if (!m.matches()) continue;
            String label = m.group(1).trim();
            if (label.split("\\s+").length > 5) continue;
            put(fields, label, m.group(2).trim(), 0.95, line);
        }

        // 2) parties from "between X ("Client") and Y ("Vendor")"
        Matcher pm = PARTIES.matcher(text.replace('\n', ' '));
        if (pm.find()) {
            put(fields, "Party A", clean(pm.group(1)), 0.85, pm.group());
            put(fields, "Party B", clean(pm.group(2)), 0.85, pm.group());
        }

        // 3) typed facts, labelled from clause titles / keywords on the same line
        for (String raw : lines) {
            String line = raw.strip();
            if (line.isEmpty() || LABELLED.matcher(line).matches()) continue;
            String clause = clauseTitle(line);
            for (Fact f : facts(line)) {
                String base = clause != null ? clause : keywordLabel(line, f.start());
                double conf = clause != null ? 0.85 : base != null ? 0.75 : 0.6;
                String label = (base == null ? f.category() : base + " – " + f.category().toLowerCase(Locale.ROOT));
                put(fields, label, f.value(), conf, line);
            }
        }

        // 4) contact details
        collectSimple(fields, "Email", EMAIL, text, 0.9);
        collectSimple(fields, "Phone", PHONE, text, 0.7);

        String[] type = classify(text, title);
        List<Field> list = new ArrayList<>(fields.values());
        if (list.size() > 40) list = new ArrayList<>(list.subList(0, 40));
        return new Result(type[0], Double.parseDouble(type[1]), list);
    }

    private static void collectSimple(Map<String, Field> fields, String label, Pattern p, String text, double conf) {
        Matcher m = p.matcher(text);
        int n = 0;
        while (m.find() && n < 5) {
            if (fields.values().stream().anyMatch(f -> f.value().contains(m.group()))) continue;
            put(fields, label, m.group(), conf, m.group());
            n++;
        }
    }

    private static void put(Map<String, Field> fields, String label, String value, double conf, String source) {
        value = value.replaceAll("\\s+", " ").trim();
        if (value.isEmpty()) return;
        String key = label.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_|_$", "");
        String unique = key;
        int i = 2;
        while (fields.containsKey(unique)) {
            if (fields.get(unique).value().equalsIgnoreCase(value)) return; // exact duplicate
            unique = key + "_" + i++;
        }
        fields.put(unique, new Field(unique, i > 2 ? label + " (" + (i - 1) + ")" : label, value, conf,
            source.length() > 160 ? source.substring(0, 160) + "…" : source));
    }

    private static String clean(String s) {
        return s.replaceAll("[\"“”]", "").replaceAll("^\\W+|\\W+$", "").trim();
    }

    public static String clauseTitle(String line) {
        Matcher m = CLAUSE_TITLE.matcher(line);
        return m.find() ? m.group(1).trim() : null;
    }

    private static final String[] KEYWORDS = {"total", "subtotal", "tax", "fee", "fees", "price", "salary", "deposit",
        "penalty", "interest", "retention", "notice", "term", "renewal", "effective", "expiry", "expires", "due",
        "invoice", "payment", "termination", "delivery", "warranty"};

    private static String keywordLabel(String line, int at) {
        String before = line.substring(0, Math.max(0, at)).toLowerCase(Locale.ROOT);
        String best = null;
        int bestAt = -1;
        for (String k : KEYWORDS) {
            int i = before.lastIndexOf(k);
            if (i > bestAt) { bestAt = i; best = k; }
        }
        return best == null ? null : Character.toUpperCase(best.charAt(0)) + best.substring(1);
    }

    /** Returns {type, confidence}. */
    public static String[] classify(String text, String title) {
        String t = (title + " " + text).toLowerCase(Locale.ROOT);
        Map<String, String[]> kinds = new LinkedHashMap<>();
        kinds.put("Invoice", new String[]{"invoice", "bill to", "amount due", "subtotal", "total due", "purchase order", "qty"});
        kinds.put("Contract", new String[]{"agreement", "party", "parties", "termination", "governing law", "hereby", "indemn", "confidential", "services", "renew"});
        kinds.put("Resume / Job description", new String[]{"experience", "skills", "responsibilities", "qualification", "candidate", "education", "full-time", "resume"});
        kinds.put("Report / Policy", new String[]{"policy", "report", "summary", "findings", "procedure", "compliance", "quarter", "revenue"});
        String bestType = "General document";
        int best = 0, total = 0;
        for (var e : kinds.entrySet()) {
            int score = 0;
            for (String k : e.getValue()) if (t.contains(k)) score++;
            total += score;
            if (score > best) { best = score; bestType = e.getKey(); }
        }
        double conf = best == 0 ? 0.3 : Math.min(0.97, 0.45 + 0.15 * best + (total == best ? 0.1 : 0));
        return new String[]{best >= 2 ? bestType : "General document", String.format(Locale.ROOT, "%.2f", best >= 2 ? conf : 0.3)};
    }
}
