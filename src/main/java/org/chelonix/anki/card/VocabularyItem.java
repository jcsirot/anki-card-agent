package org.chelonix.anki.card;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * A single vocabulary item explained in the context of the example sentence.
 */
public record VocabularyItem(
        @JsonProperty("word")           String word,
        @JsonProperty("dictionaryForm") String dictionaryForm,
        @JsonProperty("reading")        String reading,
        @JsonProperty("partOfSpeech")   PartOfSpeech partOfSpeech,
        @JsonProperty("definition")     String definition
) {}
