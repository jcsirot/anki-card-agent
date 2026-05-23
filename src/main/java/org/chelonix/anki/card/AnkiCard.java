package org.chelonix.anki.card;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

/**
 * Represents a generated Anki flashcard for a Japanese example sentence.
 */
public record AnkiCard(
        @JsonProperty("sentence")    String sentence,
        @JsonProperty("translation") String translation,
        @JsonProperty("imagePrompt") String imagePrompt,
        @JsonProperty("grammar")     GrammarSection grammar,
        @JsonProperty("vocabulary")  List<VocabularyItem> vocabulary
) {}
