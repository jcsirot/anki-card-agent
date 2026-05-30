package org.chelonix.anki.card;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Grammar explanation for a given grammar point in the context of the sentence.
 * {@code constructionHtml} is optionally populated server-side after the AI call
 * and is not part of the AI response schema.
 */
public record GrammarSection(
        @JsonProperty("title")            String title,
        @JsonProperty("definition")       String definition,
        @JsonProperty("construction")     String construction,
        @JsonProperty("constructionHtml") String constructionHtml
) {
    /** Convenience constructor used in tests and by the AI deserializer (no HTML yet). */
    public GrammarSection(String title, String definition, String construction) {
        this(title, definition, construction, null);
    }
}
