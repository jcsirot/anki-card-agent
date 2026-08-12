package org.chelonix.anki.anki;

import org.chelonix.anki.card.AnkiCard;
import org.chelonix.anki.card.VocabularyItem;
import org.chelonix.anki.card.PartOfSpeech;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.chelonix.anki.anki.AnkiFields.*;

/**
 * Maps an {@link AnkiCard} to a flat map of Anki note fields,
 * matching the front/back templates.
 */
public class AnkiNoteMapper {

    private AnkiNoteMapper() {}

    /**
     * Converts an {@link AnkiCard} into a field map ready to send to AnkiConnect.
     * Vocabulary is pre-rendered as HTML since Anki templates don't support loops.
     * If {@code card.grammar().constructionHtml()} is set it is used for the
     * {@code GrammarConstruction} field; otherwise the raw text construction is used.
     */
    public static Map<String, String> toFields(AnkiCard card, String sentenceWithFurigana) {
        Map<String, String> fields = new LinkedHashMap<>();

        fields.put(SENTENCE,               escape(card.sentence()));
        fields.put(SENTENCE_WITH_FURIGANA, escape(sentenceWithFurigana != null ? sentenceWithFurigana : card.sentence()));
        fields.put(TRANSLATION,            nlToBr(escape(card.translation())));
        // Left empty on purpose: when the browser attaches an image it passes it to
        // AnkiConnect as a `picture` entry targeting this field, and AnkiConnect writes
        // the <img> tag itself. The image never reaches the server.
        fields.put(IMAGE, "");

        if (card.grammar() != null) {
            fields.put(GRAMMAR_POINT,      escape(card.grammar().title()));
            fields.put(GRAMMAR_DEFINITION, escape(card.grammar().definition()));
            // constructionHtml is the only field carrying intentional markup. Callers validate it with
            // GrammarDiagramSanitizer — on generation in CardResource, and again on the way in for a
            // card edited in the browser — so it is inserted as-is here.
            String construction = (card.grammar().constructionHtml() != null && !card.grammar().constructionHtml().isBlank())
                    ? card.grammar().constructionHtml()
                    : escape(card.grammar().construction());
            fields.put(GRAMMAR_CONSTRUCTION, construction);
        } else {
            fields.put(GRAMMAR_POINT,        "");
            fields.put(GRAMMAR_DEFINITION,   "");
            fields.put(GRAMMAR_CONSTRUCTION, "");
        }

        fields.put(VOCABULARY, renderVocabularyHtml(card));

        return fields;
    }

    private static String nlToBr(String text) {
        if (text == null) return "";
        return text.replace("\r\n", "<br>").replace("\n", "<br>");
    }

    /**
     * Escapes text destined for an Anki field. Every field of the note type is rendered as HTML, so a
     * definition or translation containing {@code <}, {@code >} or {@code &} would otherwise corrupt
     * the card — or inject markup, since this text comes from the AI and from user input.
     * The sole exception is the grammar diagram, which is intentional markup validated beforehand.
     */
    private static String escape(String text) {
        if (text == null) return "";
        return text.replace("&", "&amp;")
                   .replace("<", "&lt;")
                   .replace(">", "&gt;")
                   .replace("\"", "&quot;");
    }

    private static String renderVocabularyHtml(AnkiCard card) {
        if (card.vocabulary() == null || card.vocabulary().isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (VocabularyItem item : card.vocabulary()) {
            sb.append("<div class=\"vocab-item\">");

            sb.append("<div class=\"vocab-meta\">");
            sb.append("<span class=\"vocab-word\">").append(escape(item.dictionaryForm())).append("</span>");
            if (item.reading() != null && !item.reading().isBlank() && hasKanji(item.dictionaryForm())) {
                sb.append("<span class=\"vocab-reading\">").append(escape(item.reading())).append("</span>");
            }
            sb.append("<span class=\"word-type ").append(wordTypeCssClass(item.partOfSpeech())).append("\">")
              .append(wordTypeLabel(item.partOfSpeech()))
              .append("</span>");
            sb.append("</div>");

            sb.append("<div class=\"vocab-definition\">").append(escape(item.definition())).append("</div>");
            sb.append("</div>");
        }
        return sb.toString();
    }

    /** Returns true if the string contains at least one kanji character. */
    private static boolean hasKanji(String text) {
        if (text == null) return false;
        return text.chars().anyMatch(c ->
                (c >= 0x4E00 && c <= 0x9FFF) ||
                (c >= 0x3400 && c <= 0x4DBF) ||
                (c >= 0xF900 && c <= 0xFAFF));
    }

    private static String wordTypeLabel(PartOfSpeech pos) {
        if (pos == null) return "";
        return switch (pos) {
            case VERB_TRANSITIVE   -> "vt.";
            case VERB_INTRANSITIVE -> "vi.";
            case VERB_SURU         -> "vs.";
            case ADJ_I             -> "i-adj.";
            case ADJ_NA            -> "na-adj.";
            case NOUN              -> "n.";
            case ADVERB            -> "adv.";
            case EXPRESSION        -> "exp.";
            case OTHER             -> "";
        };
    }

    private static String wordTypeCssClass(PartOfSpeech pos) {
        if (pos == null) return "type-other";
        return switch (pos) {
            case VERB_TRANSITIVE   -> "type-verb-tr";
            case VERB_INTRANSITIVE -> "type-verb-intr";
            case VERB_SURU         -> "type-verb-suru";
            case ADJ_I             -> "type-adj-i";
            case ADJ_NA            -> "type-adj-na";
            case NOUN              -> "type-noun";
            case ADVERB            -> "type-adverb";
            case EXPRESSION        -> "type-expression";
            case OTHER             -> "type-other";
        };
    }
}
