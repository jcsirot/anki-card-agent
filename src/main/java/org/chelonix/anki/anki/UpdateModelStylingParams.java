package org.chelonix.anki.anki;

/**
 * Params for the AnkiConnect {@code updateModelStyling} action.
 *
 * Expected JSON: { "model": { "name": "...", "css": "..." } }
 */
public record UpdateModelStylingParams(Model model) {
    public record Model(String name, String css) {}
}
