package org.chelonix.anki.agent;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GrammarDiagramSanitizerTest {

    // ── accepted fragments ────────────────────────────────────────────────────

    @Test
    void acceptsSimpleDiagram() {
        String html = "<div class=\"jp-grammar\"><span class=\"jp-pill\">V-る</span>"
                + "<span class=\"jp-op\">+</span><span>ほど</span></div>";

        assertEquals(html, GrammarDiagramSanitizer.sanitize(html));
    }

    @Test
    void acceptsStackWithBracketAndAriaHidden() {
        String html = """
                <div class="jp-grammar">
                  <div class="jp-stack">
                    <div class="jp-row"><span class="jp-pill">V-る</span><span class="jp-op">/</span><span class="jp-pill">V-ない</span></div>
                    <div class="jp-row"><span class="jp-pill">N</span></div>
                  </div>
                  <span class="jp-bracket-right jp-bracket-sm" aria-hidden="true"></span>
                  <span class="jp-op">+</span>
                  <span>ほど</span>
                </div>""";

        assertEquals(html, GrammarDiagramSanitizer.sanitize(html));
    }

    @Test
    void acceptsNestedStrikeInsidePill() {
        String html = "<div class=\"jp-grammar\"><span class=\"jp-pill\">V-<span class=\"jp-strike\">ます</span></span></div>";

        assertEquals(html, GrammarDiagramSanitizer.sanitize(html));
    }

    @Test
    void stripsMarkdownCodeFence() {
        String html = "<div class=\"jp-grammar\"><span class=\"jp-pill\">N</span></div>";

        assertEquals(html, GrammarDiagramSanitizer.sanitize("```html\n" + html + "\n```"));
    }

    @Test
    void stripsGenericCodeFence() {
        String html = "<div class=\"jp-grammar\"><span>ほど</span></div>";

        assertEquals(html, GrammarDiagramSanitizer.sanitize("```\n" + html + "\n```"));
    }

    @Test
    void acceptsEmptyRoot() {
        assertEquals("<div class=\"jp-grammar\"></div>",
                GrammarDiagramSanitizer.sanitize("<div class=\"jp-grammar\"></div>"));
    }

    @Test
    void acceptsLeadingAndTrailingWhitespace() {
        String html = "<div class=\"jp-grammar\"><span class=\"jp-pill\">N</span></div>";

        assertEquals(html, GrammarDiagramSanitizer.sanitize("  \n" + html + "\n  "));
    }

    // ── rejected: dangerous content ───────────────────────────────────────────

    @ParameterizedTest
    @ValueSource(strings = {
            "<div class=\"jp-grammar\"><script>alert(1)</script></div>",
            "<div class=\"jp-grammar\"><img src=x onerror=alert(1)></div>",
            "<div class=\"jp-grammar\"><span class=\"jp-pill\" onclick=\"alert(1)\">N</span></div>",
            "<div class=\"jp-grammar\"><span class=\"jp-pill\" onclick=alert(1)>N</span></div>",
            "<div class=\"jp-grammar\"><span style=\"position:fixed;inset:0\">N</span></div>",
            "<div class=\"jp-grammar\"><a href=\"https://evil.example\">N</a></div>",
            "<div class=\"jp-grammar\"><!-- comment --></div>",
            "<div class=\"jp-grammar\"><iframe src=\"https://evil.example\"></iframe></div>",
    })
    void rejectsDangerousMarkup(String html) {
        assertEquals("", GrammarDiagramSanitizer.sanitize(html));
    }

    // ── rejected: outside the component system ────────────────────────────────

    @ParameterizedTest
    @ValueSource(strings = {
            "<div class=\"jp-grammar\"><span class=\"not-a-jp-class\">N</span></div>",
            "<div class=\"jp-grammar\"><span class=\"jp-pill evil\">N</span></div>",
            "<div class=\"jp-grammar\"><span class=\"jp-pill\" id=\"x\">N</span></div>",
            "<div class=\"jp-grammar\"><span class=\"jp-pill\" aria-hidden=\"yes\">N</span></div>",
    })
    void rejectsMarkupOutsideTheComponentSystem(String html) {
        assertEquals("", GrammarDiagramSanitizer.sanitize(html));
    }

    // ── rejected: malformed structure ─────────────────────────────────────────

    @ParameterizedTest
    @ValueSource(strings = {
            "<div class=\"jp-grammar\"><span class=\"jp-pill\">N</div>",       // mismatched close
            "<div class=\"jp-grammar\"><span class=\"jp-pill\">N</span>",      // unclosed root
            "<div class=\"jp-stack\"><span class=\"jp-pill\">N</span></div>",  // root is not jp-grammar
            "<span class=\"jp-grammar\">N</span>",                             // root is not a div
            "Voici le diagramme : <div class=\"jp-grammar\">N</div>",          // text before the root
            "<div class=\"jp-grammar\">N</div> et voilà",                      // text after the root
            "<div class=\"jp-grammar\">N</div><div class=\"jp-grammar\">N</div>", // two roots
            "<div class=\"jp-grammar\">a < b</div>",                           // stray '<'
            "<div class=\"jp-grammar\"></span></div>",                         // close without open
    })
    void rejectsMalformedStructure(String html) {
        assertEquals("", GrammarDiagramSanitizer.sanitize(html));
    }

    // ── rejected: empty and oversized input ───────────────────────────────────

    @Test
    void rejectsNull() {
        assertEquals("", GrammarDiagramSanitizer.sanitize(null));
    }

    @Test
    void rejectsBlank() {
        assertEquals("", GrammarDiagramSanitizer.sanitize("   \n  "));
    }

    @Test
    void rejectsPlainTextConstruction() {
        assertEquals("", GrammarDiagramSanitizer.sanitize("V-る + ことがある"));
    }

    @Test
    void rejectsOversizedFragment() {
        String html = "<div class=\"jp-grammar\">" + "あ".repeat(9000) + "</div>";

        assertEquals("", GrammarDiagramSanitizer.sanitize(html));
    }
}
