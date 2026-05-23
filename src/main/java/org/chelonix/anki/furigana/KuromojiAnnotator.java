package org.chelonix.anki.furigana;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.chelonix.anki.analysis.MorphologicalAnalyzer;
import org.chelonix.anki.analysis.Token;

/**
 * Furigana annotator backed by Kuromoji IPAdic morphological analysis.
 * Tokens containing kanji are annotated as {@code surface[reading]};
 * pure-kana and punctuation tokens are output verbatim.
 */
@ApplicationScoped
public class KuromojiAnnotator implements FuriganaAnnotator {

    @Inject
    MorphologicalAnalyzer analyzer;

    @Override
    public String providerId() {
        return "kuromoji";
    }

    @Override
    public String annotate(String sentence) {
        StringBuilder sb = new StringBuilder();
        for (Token token : analyzer.analyze(sentence)) {
            String surface = token.surface();
            String reading = token.reading();
            if (hasKanji(surface) && reading != null && !reading.isBlank() && !reading.equals(surface)) {
                sb.append(surface).append('[').append(reading).append(']');
            } else {
                sb.append(surface);
            }
        }
        return sb.toString();
    }

    /** Returns true if the string contains at least one CJK kanji character. */
    private static boolean hasKanji(String text) {
        return text.chars().anyMatch(c ->
                (c >= 0x4E00 && c <= 0x9FFF) ||   // CJK Unified Ideographs
                (c >= 0x3400 && c <= 0x4DBF) ||   // CJK Extension A
                (c >= 0xF900 && c <= 0xFAFF)       // CJK Compatibility Ideographs
        );
    }
}
