package org.chelonix.anki.analysis;

import com.atilika.kuromoji.ipadic.Tokenizer;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;

/**
 * Morphological analyzer for Japanese text using Kuromoji IPAdic.
 * The {@link Tokenizer} is expensive to initialize so it is built once at startup.
 */
@ApplicationScoped
public class MorphologicalAnalyzer {

    private final Tokenizer tokenizer = new Tokenizer();

    public List<Token> analyze(String sentence) {
        return tokenizer.tokenize(sentence).stream()
                .map(t -> new Token(
                        t.getSurface(),
                        t.getBaseForm(),
                        katakanaToHiragana(t.getReading()),
                        t.getPartOfSpeechLevel1(),
                        t.getPartOfSpeechLevel2()
                ))
                .toList();
    }

    /**
     * Annotates a sentence with furigana using Anki bracket notation: 漢字[かんじ].
     * A space is prepended before each annotated token so Anki's furigana renderer
     * correctly aligns the ruby reading above the kanji.
     * Pure kana and punctuation tokens are output verbatim.
     */
    public String annotateAnki(String sentence) {
        StringBuilder sb = new StringBuilder();
        for (Token token : analyze(sentence)) {
            String surface = token.surface();
            String reading = token.reading();
            if (hasKanji(surface) && reading != null && !reading.isBlank() && !reading.equals(surface)) {
                sb.append(' ').append(surface).append('[').append(reading).append(']');
            } else {
                sb.append(surface);
            }
        }
        return sb.toString().stripLeading();
    }

    /**
     * Annotates a sentence with furigana using HTML {@code <ruby>} tags.
     * Only kanji-containing tokens are wrapped; pure kana tokens are output verbatim.
     */
    public String annotateRuby(String sentence) {
        StringBuilder sb = new StringBuilder();
        for (Token token : analyze(sentence)) {
            String surface = token.surface();
            String reading = token.reading();
            if (hasKanji(surface) && reading != null && !reading.isBlank() && !reading.equals(surface)) {
                sb.append("<ruby>").append(surface)
                  .append("<rt>").append(reading).append("</rt>")
                  .append("</ruby>");
            } else {
                sb.append(surface);
            }
        }
        return sb.toString();
    }

    /** Returns true if the string contains at least one kanji character. */
    private static boolean hasKanji(String text) {
        return text.chars().anyMatch(c ->
                (c >= 0x4E00 && c <= 0x9FFF) ||
                (c >= 0x3400 && c <= 0x4DBF) ||
                (c >= 0xF900 && c <= 0xFAFF));
    }

    /** Converts a katakana string to hiragana (readings from Kuromoji are in katakana). */
    private static String katakanaToHiragana(String katakana) {
        if (katakana == null || katakana.equals("*")) return null;
        StringBuilder sb = new StringBuilder(katakana.length());
        for (char c : katakana.toCharArray()) {
            // Katakana range: \u30A1-\u30F6 → shift by -0x60 to get hiragana
            sb.append((c >= '\u30A1' && c <= '\u30F6') ? (char) (c - 0x60) : c);
        }
        return sb.toString();
    }
}
