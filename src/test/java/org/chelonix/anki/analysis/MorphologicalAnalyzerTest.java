package org.chelonix.anki.analysis;

import org.chelonix.anki.dictionary.JMDictService;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MorphologicalAnalyzerTest {

    private static MorphologicalAnalyzer analyzer;

    @BeforeAll
    static void setup() {
        analyzer = new MorphologicalAnalyzer(new JMDictService());
    }

    // ── annotateAnki ─────────────────────────────────────────────────────────

    @Test
    void annotateAnki_kanjiGetsReading() {
        String result = analyzer.annotateAnki("私は学生です。");
        // 私 is the first token — no leading space after stripLeading()
        assertTrue(result.contains("私["), "私 should have a reading: " + result);
        // 学生 is mid-sentence — must be preceded by a space
        assertTrue(result.contains(" 学生["), "学生 should be preceded by a space: " + result);
    }

    @Test
    void annotateAnki_spacePrependedBeforeAnnotatedToken() {
        // mid-sentence kanji must have a preceding space
        String result = analyzer.annotateAnki("彼は映画を見る。");
        assertTrue(result.contains(" 映画["), "mid-sentence annotated token should be preceded by space: " + result);
    }

    @Test
    void annotateAnki_hiraganaNotAnnotated() {
        String result = analyzer.annotateAnki("あした映画を見る。");
        assertFalse(result.contains("あした["), "hiragana should not be annotated: " + result);
    }

    @Test
    void annotateAnki_katakanaNotAnnotated() {
        String result = analyzer.annotateAnki("コーヒーを飲む。");
        assertFalse(result.contains("コーヒー["), "katakana should not be annotated: " + result);
    }

    @Test
    void annotateAnki_noBrackets_whenPureKana() {
        String result = analyzer.annotateAnki("これはペンです。");
        assertFalse(result.contains("["), "pure kana sentence should produce no brackets: " + result);
    }

    @Test
    void annotateAnki_noRubyTags() {
        String result = analyzer.annotateAnki("私は学生です。");
        assertFalse(result.contains("<ruby>"), "annotateAnki should not produce ruby tags");
    }

    // ── annotateRuby ─────────────────────────────────────────────────────────

    @Test
    void annotateRuby_kanjiGetsRubyTag() {
        String result = analyzer.annotateRuby("私は学生です。");
        assertTrue(result.contains("<ruby>私<rt>"), "私 should be wrapped in ruby tags: " + result);
        assertTrue(result.contains("<ruby>学生<rt>"), "学生 should be wrapped in ruby tags: " + result);
        assertTrue(result.contains("</rt></ruby>"), "ruby tags should be properly closed: " + result);
    }

    @Test
    void annotateRuby_hiraganaNotAnnotated() {
        String result = analyzer.annotateRuby("あした映画を見る。");
        assertFalse(result.contains("<ruby>あした"), "hiragana should not be annotated: " + result);
    }

    @Test
    void annotateRuby_katakanaNotAnnotated() {
        String result = analyzer.annotateRuby("コーヒーを飲む。");
        assertFalse(result.contains("<ruby>コーヒー"), "katakana should not be annotated: " + result);
    }

    @Test
    void annotateRuby_noBracketNotation() {
        String result = analyzer.annotateRuby("私は学生です。");
        assertFalse(result.contains("["), "annotateRuby should not produce bracket notation");
    }

    @Test
    void annotateRuby_pureKanaSentenceProducesNoRubyTags() {
        String result = analyzer.annotateRuby("これはペンです。");
        assertFalse(result.contains("<ruby>"), "pure kana sentence should produce no ruby tags: " + result);
    }

    // ── postProcess ──────────────────────────────────────────────────────────

    @Test
    void analyze_particlesAreNotMergedIntoCompoundNoun() {
        // と (particle) + の (particle) must not be merged into a "との" compound noun,
        // even though "との" exists as a JMDict entry.
        var tokens = analyzer.analyze("サムライブルーの熱き挑戦とブラジルとの激闘");
        boolean hasMergedTonoNoun = tokens.stream()
                .anyMatch(t -> "との".equals(t.surface()) && "名詞".equals(t.partOfSpeech()));
        assertFalse(hasMergedTonoNoun, "と and の should not be merged into a noun: " + tokens);
    }

    @Test
    void analyze_causativeSuffixMergedWithVerb() {
        // 片付け(動詞,自立) + させ(動詞,接尾: causative suffix) + た(助動詞) must merge into
        // a single verb token, not be split across separate tokens.
        var tokens = analyzer.analyze("母は私に自分の部屋を片付けさせた。");
        boolean hasSeparateSase = tokens.stream()
                .anyMatch(t -> "させ".equals(t.surface()) || "た".equals(t.surface()));
        assertFalse(hasSeparateSase, "させ and た should not remain standalone tokens: " + tokens);

        boolean hasMergedCausativeVerb = tokens.stream()
                .anyMatch(t -> "片付けさせた".equals(t.surface()) && "動詞".equals(t.partOfSpeech()));
        assertTrue(hasMergedCausativeVerb, "片付け, させ and た should merge into one verb: " + tokens);
    }


    // ── shared behaviour ─────────────────────────────────────────────────────

    @Test
    void bothMethods_preserveOriginalCharacters() {
        String sentence = "私はコーヒーが好きです。";
        String anki = analyzer.annotateAnki(sentence);
        String ruby = analyzer.annotateRuby(sentence);
        assertTrue(anki.contains("コーヒー"), "annotateAnki should preserve katakana: " + anki);
        assertTrue(ruby.contains("コーヒー"), "annotateRuby should preserve katakana: " + ruby);
    }
}
