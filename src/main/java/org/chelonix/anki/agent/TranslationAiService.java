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
            Translate the given Japanese sentence into French. The result is used on a flashcard by a
            French speaker learning Japanese, so it has to read as natural French while still letting the
            learner map it back onto the Japanese.

            When the two goals conflict, natural French wins: produce idiomatic French first, and among the
            natural phrasings available prefer the one that keeps the order and the segmentation of the
            Japanese clauses. Never produce awkward French in order to mirror the Japanese word order.

            Register: reflect the politeness level of the original. A sentence in ですます or 敬語 becomes
            formal French (vouvoiement in dialogue); a sentence in plain form addressed to someone becomes
            familiar French (tutoiement). Keep a neutral register for narration or description, where
            neither applies.

            Preserve line breaks from the original: if the sentence spans multiple lines,
            the translation must have the same number of lines in the same order.

            Keep proper nouns in rōmaji rather than translating them.
            If the input is not Japanese, return it unchanged rather than attempting a translation.

            Respond with the French translation only — no markdown, no explanation, no extra text,
            no quotes around the result.
            """)
    @UserMessage("Sentence: {sentence}")
    String translate(@V("sentence") String sentence);
}
