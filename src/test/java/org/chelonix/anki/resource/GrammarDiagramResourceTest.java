package org.chelonix.anki.resource;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class GrammarDiagramResourceTest {

    // ── sanitize: valid inputs ─────────────────────────────────────────────────

    @Test
    void sanitize_returnsHtmlAsIs_whenValidJpGrammarFragment() {
        String html = "<div class=\"jp-grammar\"><span class=\"jp-pill\">V-る</span></div>";
        assertEquals(html, GrammarDiagramResource.sanitize(html));
    }

    @Test
    void sanitize_stripsHtmlCodeFence() {
        String fenced = "```html\n<div class=\"jp-grammar\"><span>ほど</span></div>\n```";
        String result = GrammarDiagramResource.sanitize(fenced);
        assertEquals("<div class=\"jp-grammar\"><span>ほど</span></div>", result);
    }

    @Test
    void sanitize_stripsGenericCodeFence() {
        String fenced = "```\n<div class=\"jp-grammar\"><span>ほど</span></div>\n```";
        String result = GrammarDiagramResource.sanitize(fenced);
        assertEquals("<div class=\"jp-grammar\"><span>ほど</span></div>", result);
    }

    @Test
    void sanitize_trimsLeadingAndTrailingWhitespace() {
        String html = "  \n<div class=\"jp-grammar\"></div>\n  ";
        assertEquals("<div class=\"jp-grammar\"></div>", GrammarDiagramResource.sanitize(html));
    }

    // ── sanitize: invalid / unsafe inputs ─────────────────────────────────────

    @Test
    void sanitize_returnsEmpty_whenNull() {
        assertEquals("", GrammarDiagramResource.sanitize(null));
    }

    @Test
    void sanitize_returnsEmpty_whenBlank() {
        assertEquals("", GrammarDiagramResource.sanitize("   "));
    }

    @Test
    void sanitize_returnsEmpty_whenMissingJpGrammarClass() {
        assertEquals("", GrammarDiagramResource.sanitize("<div class=\"other\">foo</div>"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "just text without html",
        "<script>alert('xss')</script>",
        "plain construction text V-る + ほど"
    })
    void sanitize_returnsEmpty_forNonDivContent(String input) {
        assertEquals("", GrammarDiagramResource.sanitize(input));
    }
}
