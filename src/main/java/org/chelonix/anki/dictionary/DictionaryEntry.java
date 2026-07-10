package org.chelonix.anki.dictionary;

import java.util.List;

public record DictionaryEntry(
        String word,
        List<String> alternateWords,
        List<String> readings,
        List<String> translations
) {}
