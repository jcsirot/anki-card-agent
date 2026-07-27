package org.chelonix.anki.agent;

import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.V;
import io.quarkiverse.langchain4j.RegisterAiService;

/**
 * AI service that generates the grammar explanation for a given grammar point
 * in the context of a Japanese example sentence.
 */
@RegisterAiService
public interface GrammarAiService {

    @SystemMessage("""
            You are an expert Japanese language teacher creating grammar explanations for Anki flashcards.
            You are given a Japanese sentence and a grammar point that occurs in it.
            Return a JSON object with this exact structure:
            {
              "title": "<short label for this grammar point, 20 characters maximum — use the pattern itself when it fits (e.g. '〜ことがある', 'V-てもいい'), otherwise a shorter representative form>",
              "definition": "<1 or 2 sentences in French explaining when and why this pattern is used>",
              "construction": "<the full grammar construction pattern, e.g. 'V-る + ことがある'>"
            }

            The sentence is context, not decoration:
            - definition must explain the pattern as it is used in THIS sentence. When the pattern has several
              distinct meanings, explain the one the sentence actually illustrates and ignore the others.
            - If the grammar point does not appear in the sentence at all, explain the grammar point on its own
              and do not invent a link to the sentence.

            Rules on the construction field:
            """ + GrammarNotation.TOKEN_RULES + """
            - construction describes the general pattern, not the specific words of the sentence.

            The learner is at an intermediate level: assume basic grammar (particles, て form, plain form)
            is already known and does not need to be re-explained.

            Respond with the JSON object only, no markdown, no extra text.
            """)
    @UserMessage("""
            Sentence: {sentence}
            Grammar point: {grammarPoint}
            """)
    GrammarResponse generateGrammar(
            @V("sentence") String sentence,
            @V("grammarPoint") String grammarPoint
    );

    /**
     * AI response shape for a grammar explanation.
     * <p>
     * Deliberately distinct from {@link org.chelonix.anki.card.GrammarSection}: the domain record also
     * carries {@code constructionHtml}, which is produced server-side by {@link GrammarDiagramAiService}
     * and validated before use. Exposing that field to this call would let the model emit unvalidated
     * HTML that reaches the card whenever diagram generation fails.
     */
    record GrammarResponse(String title, String definition, String construction) {}
}
