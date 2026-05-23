package org.chelonix.anki.furigana;

/**
 * Strategy interface for annotating a Japanese sentence with furigana
 * in Anki's native format: {@code 漢字[かんじ]}.
 *
 * <p>The active implementation is selected via {@code anki.furigana.provider}
 * in {@code application.properties}. Currently supported:
 * <ul>
 *   <li>{@code kuromoji} (default) — morphological analysis via Kuromoji IPAdic</li>
 *   <li>{@code ai} (future) — AI-based annotation via a dedicated agent</li>
 * </ul>
 */
public interface FuriganaAnnotator {

    /**
     * Annotates each token that contains kanji with its hiragana reading.
     *
     * @param sentence  original Japanese sentence
     * @return sentence with furigana in Anki format, e.g. {@code 東京[とうきょう]に行[い]く}
     */
    String annotate(String sentence);

    /** Unique provider identifier, must match the value of {@code anki.furigana.provider}. */
    String providerId();
}
