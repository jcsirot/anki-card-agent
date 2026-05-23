package org.chelonix.anki.analysis;

/**
 * A single morphological token produced by analyzing a Japanese sentence.
 */
public record Token(
        String surface,          // Word as it appears in the sentence
        String baseForm,         // Dictionary form (e.g. 食べる for 食べました)
        String reading,          // Hiragana reading
        String partOfSpeech,     // Main PoS (e.g. 名詞, 動詞, 助詞…)
        String partOfSpeechDetail // PoS sub-category (e.g. 自立, 接続助詞…)
) {}
