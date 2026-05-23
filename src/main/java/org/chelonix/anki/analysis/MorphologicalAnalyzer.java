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
