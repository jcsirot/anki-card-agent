package org.chelonix.anki.anki;

import org.chelonix.anki.card.AnkiCard;
import org.chelonix.anki.card.GrammarSection;
import org.chelonix.anki.card.PartOfSpeech;
import org.chelonix.anki.card.VocabularyItem;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.List;
import java.util.Map;

import static org.chelonix.anki.anki.AnkiFields.*;
import static org.junit.jupiter.api.Assertions.*;

class AnkiNoteMapperTest {

    // ── toFields: basic field mapping ────────────────────────────────────────

    @Test
    void toFields_mapsAllExpectedKeys() {
        AnkiCard card = cardWithGrammar();
        Map<String, String> fields = AnkiNoteMapper.toFields(card, null);

        assertTrue(fields.containsKey(SENTENCE));
        assertTrue(fields.containsKey(SENTENCE_WITH_FURIGANA));
        assertTrue(fields.containsKey(TRANSLATION));
        assertTrue(fields.containsKey(IMAGE));
        assertTrue(fields.containsKey(GRAMMAR_POINT));
        assertTrue(fields.containsKey(GRAMMAR_DEFINITION));
        assertTrue(fields.containsKey(GRAMMAR_CONSTRUCTION));
        assertTrue(fields.containsKey(VOCABULARY));
    }

    @Test
    void toFields_usesFuriganaWhenProvided() {
        AnkiCard card = cardWithGrammar();
        Map<String, String> fields = AnkiNoteMapper.toFields(card, "週末[しゅうまつ]");

        assertEquals("週末[しゅうまつ]", fields.get(SENTENCE_WITH_FURIGANA));
    }

    @Test
    void toFields_fallsBackToSentenceWhenFuriganaIsNull() {
        AnkiCard card = cardWithGrammar();
        Map<String, String> fields = AnkiNoteMapper.toFields(card, null);

        assertEquals(card.sentence(), fields.get(SENTENCE_WITH_FURIGANA));
    }

    @Test
    void toFields_imageFieldIsEmpty() {
        Map<String, String> fields = AnkiNoteMapper.toFields(cardWithGrammar(), null);
        assertEquals("", fields.get(IMAGE));
    }

    // ── toFields: grammar section ─────────────────────────────────────────────

    @Test
    void toFields_mapsGrammarFields_whenGrammarPresent() {
        AnkiCard card = cardWithGrammar();
        Map<String, String> fields = AnkiNoteMapper.toFields(card, null);

        assertEquals("〜ことがある", fields.get(GRAMMAR_POINT));
        assertEquals("Exprime une action occasionnelle.", fields.get(GRAMMAR_DEFINITION));
        assertEquals("V-る + ことがある", fields.get(GRAMMAR_CONSTRUCTION));
    }

    @Test
    void toFields_leavesGrammarFieldsEmpty_whenGrammarIsNull() {
        AnkiCard card = cardWithoutGrammar();
        Map<String, String> fields = AnkiNoteMapper.toFields(card, null);

        assertEquals("", fields.get(GRAMMAR_POINT));
        assertEquals("", fields.get(GRAMMAR_DEFINITION));
        assertEquals("", fields.get(GRAMMAR_CONSTRUCTION));
    }

    // ── toFields: translation newline conversion ──────────────────────────────

    @Test
    void toFields_convertsUnixNewlinesToBr() {
        AnkiCard card = new AnkiCard("文。", "line1\nline2", "prompt", null, List.of());
        Map<String, String> fields = AnkiNoteMapper.toFields(card, null);

        assertEquals("line1<br>line2", fields.get(TRANSLATION));
    }

    @Test
    void toFields_convertsWindowsNewlinesToBr() {
        AnkiCard card = new AnkiCard("文。", "line1\r\nline2", "prompt", null, List.of());
        Map<String, String> fields = AnkiNoteMapper.toFields(card, null);

        assertEquals("line1<br>line2", fields.get(TRANSLATION));
    }

    // ── vocabulary HTML rendering ─────────────────────────────────────────────

    @Test
    void toFields_vocabularyIsEmpty_whenListIsEmpty() {
        AnkiCard card = new AnkiCard("文。", "Phrase.", "prompt", null, List.of());
        Map<String, String> fields = AnkiNoteMapper.toFields(card, null);

        assertEquals("", fields.get(VOCABULARY));
    }

    @Test
    void toFields_vocabularyIsEmpty_whenListIsNull() {
        AnkiCard card = new AnkiCard("文。", "Phrase.", "prompt", null, null);
        Map<String, String> fields = AnkiNoteMapper.toFields(card, null);

        assertEquals("", fields.get(VOCABULARY));
    }

    @Test
    void toFields_vocabularyHtml_containsWordAndDefinition() {
        AnkiCard card = cardWith(new VocabularyItem("映画", "映画", "えいが", PartOfSpeech.NOUN, "film"));
        String html = AnkiNoteMapper.toFields(card, null).get(VOCABULARY);

        assertTrue(html.contains("映画"));
        assertTrue(html.contains("film"));
    }

    @Test
    void toFields_vocabularyHtml_containsReading_whenPresent() {
        AnkiCard card = cardWith(new VocabularyItem("映画", "映画", "えいが", PartOfSpeech.NOUN, "film"));
        String html = AnkiNoteMapper.toFields(card, null).get(VOCABULARY);

        assertTrue(html.contains("えいが"));
    }

    @Test
    void toFields_vocabularyHtml_omitsReadingSpan_whenReadingIsNull() {
        AnkiCard card = cardWith(new VocabularyItem("そして", "そして", null, PartOfSpeech.EXPRESSION, "et puis"));
        String html = AnkiNoteMapper.toFields(card, null).get(VOCABULARY);

        assertFalse(html.contains("vocab-reading"));
    }

    @Test
    void toFields_vocabularyHtml_omitsReadingSpan_whenReadingIsBlank() {
        AnkiCard card = cardWith(new VocabularyItem("そして", "そして", "  ", PartOfSpeech.EXPRESSION, "et puis"));
        String html = AnkiNoteMapper.toFields(card, null).get(VOCABULARY);

        assertFalse(html.contains("vocab-reading"));
    }

    @Test
    void toFields_vocabularyHtml_rendersOneEntryPerItem() {
        AnkiCard card = new AnkiCard("文。", "Phrase.", "prompt", null, List.of(
                new VocabularyItem("映画", "映画", "えいが", PartOfSpeech.NOUN, "film"),
                new VocabularyItem("見る", "見る", "みる", PartOfSpeech.VERB_TRANSITIVE, "regarder")
        ));
        String html = AnkiNoteMapper.toFields(card, null).get(VOCABULARY);

        assertEquals(2, countOccurrences(html, "vocab-item"));
    }

    // ── CSS classes and labels for all PartOfSpeech values ───────────────────

    @ParameterizedTest
    @EnumSource(PartOfSpeech.class)
    void toFields_vocabularyHtml_rendersWithoutError_forEveryPartOfSpeech(PartOfSpeech pos) {
        AnkiCard card = cardWith(new VocabularyItem("語", "語", "ご", pos, "mot"));
        assertDoesNotThrow(() -> AnkiNoteMapper.toFields(card, null));
    }

    @Test
    void toFields_vocabularyHtml_containsNounCssClass() {
        AnkiCard card = cardWith(new VocabularyItem("映画", "映画", "えいが", PartOfSpeech.NOUN, "film"));
        String html = AnkiNoteMapper.toFields(card, null).get(VOCABULARY);

        assertTrue(html.contains("type-noun"));
        assertTrue(html.contains("n."));
    }

    @Test
    void toFields_vocabularyHtml_containsVerbTransitiveCssClass() {
        AnkiCard card = cardWith(new VocabularyItem("見る", "見る", "みる", PartOfSpeech.VERB_TRANSITIVE, "voir"));
        String html = AnkiNoteMapper.toFields(card, null).get(VOCABULARY);

        assertTrue(html.contains("type-verb-tr"));
        assertTrue(html.contains("vt."));
    }

    // ── AnkiConnectRequest convenience constructor ────────────────────────────

    @Test
    void ankiConnectRequest_defaultVersionIs6() {
        var req = new AnkiConnectRequest<>("version", null);
        assertEquals(6, req.version());
    }

    @Test
    void ankiConnectRequest_setsActionAndParams() {
        var params = new AddNoteParams(new AnkiNote("Deck", "Model", Map.of(), List.of()));
        var req = new AnkiConnectRequest<>("addNote", params);

        assertEquals("addNote", req.action());
        assertEquals(params, req.params());
    }

    // ── toFields: grammar constructionHtml in GrammarSection ─────────────────

    @Test
    void toFields_usesConstructionHtml_whenPresentInGrammarSection() {
        String diagramHtml = "<div class=\"jp-grammar\"><span class=\"jp-pill\">V-る</span></div>";
        AnkiCard card = new AnkiCard(
                "週末に映画を見ることがある。",
                "Il m'arrive de regarder des films le week-end.",
                "prompt",
                new GrammarSection("〜ことがある", "Exprime une action occasionnelle.", "V-る + ことがある", diagramHtml),
                List.of()
        );

        Map<String, String> fields = AnkiNoteMapper.toFields(card, null);

        assertEquals(diagramHtml, fields.get(GRAMMAR_CONSTRUCTION));
    }

    @Test
    void toFields_fallsBackToRawConstruction_whenConstructionHtmlIsNull() {
        Map<String, String> fields = AnkiNoteMapper.toFields(cardWithGrammar(), null);

        assertEquals("V-る + ことがある", fields.get(GRAMMAR_CONSTRUCTION));
    }

    @Test
    void toFields_fallsBackToRawConstruction_whenConstructionHtmlIsBlank() {
        AnkiCard card = new AnkiCard(
                "文。", "Phrase.", "prompt",
                new GrammarSection("〜ことがある", "def", "V-る + ことがある", "  "),
                List.of()
        );

        assertEquals("V-る + ことがある", AnkiNoteMapper.toFields(card, null).get(GRAMMAR_CONSTRUCTION));
    }

    // ── HTML escaping of text fields ──────────────────────────────────────────

    @Test
    void toFields_escapesHtmlInTranslation() {
        AnkiCard card = new AnkiCard("文。", "5 < 10 & \"vrai\"", "prompt", null, List.of());
        Map<String, String> fields = AnkiNoteMapper.toFields(card, null);

        assertEquals("5 &lt; 10 &amp; &quot;vrai&quot;", fields.get(TRANSLATION));
    }

    @Test
    void toFields_escapesHtmlInTranslation_beforeConvertingNewlines() {
        AnkiCard card = new AnkiCard("文。", "a < b\nc > d", "prompt", null, List.of());
        Map<String, String> fields = AnkiNoteMapper.toFields(card, null);

        assertEquals("a &lt; b<br>c &gt; d", fields.get(TRANSLATION));
    }

    @Test
    void toFields_escapesHtmlInGrammarTitleAndDefinition() {
        AnkiCard card = new AnkiCard(
                "文。", "Phrase.", "prompt",
                new GrammarSection("<b>titre</b>", "définition <script>", "V-る"),
                List.of());
        Map<String, String> fields = AnkiNoteMapper.toFields(card, null);

        assertEquals("&lt;b&gt;titre&lt;/b&gt;", fields.get(GRAMMAR_POINT));
        assertFalse(fields.get(GRAMMAR_DEFINITION).contains("<script>"));
    }

    @Test
    void toFields_escapesHtmlInVocabularyDefinition() {
        AnkiCard card = cardWith(new VocabularyItem("猫", "猫", "ねこ", PartOfSpeech.NOUN, "chat <domestique>"));
        String html = AnkiNoteMapper.toFields(card, null).get(VOCABULARY);

        assertTrue(html.contains("chat &lt;domestique&gt;"));
        assertFalse(html.contains("<domestique>"));
    }

    @Test
    void toFields_doesNotEscapeValidatedConstructionHtml() {
        String diagram = "<div class=\"jp-grammar\"><span class=\"jp-pill\">V-る</span></div>";
        AnkiCard card = new AnkiCard(
                "文。", "Phrase.", "prompt",
                new GrammarSection("〜こと", "def", "V-る + こと", diagram),
                List.of());

        assertEquals(diagram, AnkiNoteMapper.toFields(card, null).get(GRAMMAR_CONSTRUCTION));
    }

    @Test
    void toFields_escapesRawConstruction_whenNoDiagramHtml() {
        AnkiCard card = new AnkiCard(
                "文。", "Phrase.", "prompt",
                new GrammarSection("〜こと", "def", "V-る + <こと>"),
                List.of());

        assertEquals("V-る + &lt;こと&gt;", AnkiNoteMapper.toFields(card, null).get(GRAMMAR_CONSTRUCTION));
    }

    // ── helpers ───────────────────────────────────────────────────────────────

    private static AnkiCard cardWithGrammar() {
        return new AnkiCard(
                "週末に映画を見ることがある。",
                "Il m'arrive de regarder des films le week-end.",
                "A cozy living room scene on a weekend afternoon.",
                new GrammarSection("〜ことがある", "Exprime une action occasionnelle.", "V-る + ことがある"),
                List.of(new VocabularyItem("週末", "週末", "しゅうまつ", PartOfSpeech.NOUN, "week-end"))
        );
    }

    private static AnkiCard cardWithoutGrammar() {
        return new AnkiCard(
                "猫が好きです。",
                "J'aime les chats.",
                "A cute cat sitting on a windowsill.",
                null,
                List.of(new VocabularyItem("猫", "猫", "ねこ", PartOfSpeech.NOUN, "chat"))
        );
    }

    private static AnkiCard cardWith(VocabularyItem item) {
        return new AnkiCard("文。", "Phrase.", "prompt", null, List.of(item));
    }

    private static int countOccurrences(String text, String pattern) {
        int count = 0;
        int idx = 0;
        while ((idx = text.indexOf(pattern, idx)) != -1) {
            count++;
            idx += pattern.length();
        }
        return count;
    }
}
