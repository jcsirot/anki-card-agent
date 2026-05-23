package org.chelonix.anki.anki;

import java.util.List;
import java.util.Map;

/**
 * Represents an Anki note to be created via AnkiConnect.
 */
public record AnkiNote(
        String deckName,
        String modelName,
        Map<String, String> fields,
        List<String> tags
) {}
