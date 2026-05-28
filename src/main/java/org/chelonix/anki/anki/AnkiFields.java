package org.chelonix.anki.anki;

/**
 * Field names for the Anki note type managed by this application.
 * Must match the fields declared in {@code NotePayloadResource#buildModelPayload()}.
 */
public interface AnkiFields {
    String SENTENCE              = "Sentence";
    String SENTENCE_WITH_FURIGANA = "SentenceWithFurigana";
    String TRANSLATION           = "Translation";
    String IMAGE                 = "Image";
    String GRAMMAR_POINT         = "GrammarPoint";
    String GRAMMAR_DEFINITION    = "GrammarDefinition";
    String GRAMMAR_CONSTRUCTION  = "GrammarConstruction";
    String VOCABULARY            = "Vocabulary";
}
