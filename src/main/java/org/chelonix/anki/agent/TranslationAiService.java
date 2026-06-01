package org.chelonix.anki.agent;

import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.V;
import io.quarkiverse.langchain4j.RegisterAiService;

/**
 * AI service that translates a Japanese sentence into French.
 */
@RegisterAiService
public interface TranslationAiService {

    @SystemMessage("""
            You are an expert Japanese-to-French translator.
            Translate the given Japanese sentence into French. This phrase is used in an educational context for learning Japanese. 
            Provides a natural translation of the sentence while remaining as close as possible to the structure of the Japanese sentence.
            Preserve line breaks from the original: if the sentence spans multiple lines,
            the translation must have the same number of lines in the same order.
            Respond with the French translation only — no markdown, no explanation, no extra text.
            """)
    @UserMessage("Sentence: {sentence}")
    String translate(@V("sentence") String sentence);
}
