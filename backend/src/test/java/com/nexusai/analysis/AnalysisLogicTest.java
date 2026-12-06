package com.nexusai.analysis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.nexusai.common.TextService;
import java.util.List;
import org.junit.jupiter.api.Test;

class AnalysisLogicTest {
    private static final String V1 = """
        MASTER SERVICES AGREEMENT
        Effective Date: January 15, 2025
        1. Term. This agreement runs for 12 months and renews automatically unless either party gives 60 days written notice.
        2. Fees. Client shall pay Vendor USD 48,000 per year, invoiced quarterly.
        3. Payment Terms. Net 30 days from invoice date.
        4. Termination. Either party may terminate for cause with 30 days notice.
        """;
    private static final String V2 = """
        MASTER SERVICES AGREEMENT
        Effective Date: March 1, 2025
        1. Term. This agreement runs for 24 months and renews automatically unless either party gives 90 days written notice.
        2. Fees. Client shall pay Vendor USD 62,500 per year, invoiced monthly.
        3. Payment Terms. Net 30 days from invoice date.
        4. Termination. Either party may terminate for cause with 30 days notice.
        5. Confidentiality. Both parties keep all information confidential for 5 years.
        """;

    @Test
    void identicalDocumentsAreFullySimilar() {
        DocDiff.Result r = DocDiff.compare(V1, V1);
        assertEquals(100, r.similarity());
        assertEquals(0, r.changed() + r.added() + r.removed());
    }

    @Test
    void compareFindsChangedAndAddedClausesWithKeyFacts() {
        DocDiff.Result r = DocDiff.compare(V1, V2);
        assertEquals(1, r.added(), "the confidentiality clause is new");
        assertEquals(0, r.removed());
        assertEquals(3, r.changed(), "effective date, term and fees changed");
        assertTrue(r.similarity() > 40 && r.similarity() < 95);
        assertTrue(r.keyDifferences().stream().anyMatch(k -> k.category().equals("Amount")
            && "USD 48,000".equals(k.left()) && "USD 62,500".equals(k.right())));
        assertTrue(r.keyDifferences().stream().anyMatch(k -> k.category().equals("Duration")
            && k.left().contains("12 months") && k.right().contains("24 months")));
    }

    @Test
    void extractionFindsLabelledFieldsAndClassifiesInvoices() {
        String invoice = """
            INVOICE
            Invoice Number: INV-2025-0412
            Due Date: May 12, 2025
            Vendor: Acme Solutions Ltd
            Bill To: Northstar Corp
            Subtotal: $11,500.00
            Total Amount Due: $12,420.00
            """;
        FieldExtractor.Result r = FieldExtractor.extract(invoice, "invoice_0412.txt");
        assertEquals("Invoice", r.docType());
        assertTrue(r.fields().stream().anyMatch(f -> f.label().equals("Invoice Number") && f.value().equals("INV-2025-0412")));
        assertTrue(r.fields().stream().anyMatch(f -> f.label().equals("Total Amount Due") && f.value().equals("$12,420.00") && f.confidence() >= 0.9));
    }

    @Test
    void extractionUsesClauseTitlesForContractFacts() {
        FieldExtractor.Result r = FieldExtractor.extract(V1, "agreement.txt");
        assertEquals("Contract", r.docType());
        assertTrue(r.fields().stream().anyMatch(f -> f.label().equals("Fees – amount") && f.value().equals("USD 48,000")), r.fields().toString());
    }

    @Test
    void chunkingKeepsPassagesNearTargetSize() {
        String text = String.join("\n", java.util.Collections.nCopies(60, "A reasonably long line of text for chunking tests."));
        List<String> chunks = TextService.chunk(text, 700);
        assertTrue(chunks.size() > 3);
        assertTrue(chunks.stream().allMatch(c -> c.length() < 900));
    }

    @Test
    void extractiveSummaryPicksSentences() {
        String s = AnalysisService.extractiveSummary(V1 + "\n" + V2, 3);
        assertEquals(3, s.lines().count());
    }
}
