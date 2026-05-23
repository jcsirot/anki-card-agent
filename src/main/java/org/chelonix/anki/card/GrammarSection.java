package org.chelonix.anki.card;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Grammar explanation for a given grammar point in the context of the sentence.
 */
public record GrammarSection(
        @JsonProperty("title")        String title,
        @JsonProperty("definition")   String definition,
        @JsonProperty("construction") String construction
) {}
