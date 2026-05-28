package org.chelonix.anki.anki;

import java.util.List;
import java.util.Map;

/**
 * Params for the AnkiConnect {@code createModel} action.
 */
public record CreateModelParams(
        String modelName,
        List<String> inOrderFields,
        String css,
        List<Map<String, String>> cardTemplates
) {}
