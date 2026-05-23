package org.chelonix.anki.card;

import java.util.List;

/**
 * Input request to generate an Anki card from an example sentence.
 */
public record CardRequest(
        String sentence,              // Japanese example sentence
        String grammarPoint,          // Grammar pattern to explain (may be empty or null)
        List<String> vocabularyWords  // Words to include in the vocabulary section
) {}
