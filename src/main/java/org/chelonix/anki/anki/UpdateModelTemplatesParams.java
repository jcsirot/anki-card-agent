package org.chelonix.anki.anki;

import java.util.Map;

/**
 * Params for the AnkiConnect {@code updateModelTemplates} action.
 * The {@code templates} map key is the card template name (e.g. "Card 1"),
 * and the value is a map with "Front" and "Back" HTML strings.
 *
 * Expected JSON: { "model": { "name": "...", "templates": { "Card 1": { "Front": "...", "Back": "..." } } } }
 */
public record UpdateModelTemplatesParams(Model model) {
    public record Model(String name, Map<String, Map<String, String>> templates) {}
}
