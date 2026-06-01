package org.chelonix.anki.agent;

import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.V;
import io.quarkiverse.langchain4j.RegisterAiService;
import org.chelonix.anki.card.GrammarSection;

/**
 * AI service that generates the grammar explanation for a given grammar point
 * in the context of a Japanese example sentence.
 */
@RegisterAiService
public interface GrammarAiService {

    @SystemMessage("""
            You are an expert Japanese language teacher creating grammar explanations for Anki flashcards.
            Given a Japanese sentence and a grammar point, return a JSON object with this exact structure:
            {
              "title": "<short label for this grammar point — use the pattern itself if concise (e.g. '〜ことがある', 'V-てもいい'), or a shorter representative form when the full construction is long or has many variants>",
              "definition": "<1 or 2 sentences in French explaining when and why to use this grammar pattern>",
              "construction": "<the full grammar construction pattern, e.g. 'V-る + ことがある'>"
            }
            Rules:
            - construction must use specific conjugation forms — NEVER generic terms like "Phrase", "Clause", "Sentence", "Predicate" or "S".
              Use V-る, V-た, V-て, V-ない, V-ば, V-たら, い-Adj, な-Adj, N, etc.
            - construction must make connectors explicit: な-Adj+な, N+の, な-Adj+だ or N+だ where applicable.
            - Respond with the JSON object only, no markdown, no extra text.
            """)
    @UserMessage("""
            Sentence: {sentence}
            Grammar point: {grammarPoint}
            """)
    GrammarSection generateGrammar(
            @V("sentence") String sentence,
            @V("grammarPoint") String grammarPoint
    );
}
