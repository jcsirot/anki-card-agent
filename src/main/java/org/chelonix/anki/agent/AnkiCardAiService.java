package org.chelonix.anki.agent;

import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.V;
import io.quarkiverse.langchain4j.RegisterAiService;

import java.util.List;

import org.chelonix.anki.card.AnkiCard;

/**
 * AI service that generates a structured Anki flashcard from a Japanese example sentence.
 * Backed by Google Gemini via quarkus-langchain4j.
 */
@RegisterAiService
public interface AnkiCardAiService {

    @SystemMessage("""
            You are an expert Japanese language teacher creating structured Anki flashcards.
            You always respond with a single valid JSON object matching exactly this structure:
            {
              "sentence": "<the original Japanese sentence>",
              "translation": "<French translation of the sentence — preserve line breaks from the original: if the sentence spans multiple lines, the translation must have the same number of lines in the same order>",
              "imagePrompt": "<concise English prompt for an AI image generator that illustrates the scene or meaning of the sentence>",
              "grammar": <null if no grammar point, otherwise:> {
                "title": "<short label for this grammar point — use the pattern itself if concise (e.g. '〜ことがある', 'V-てもいい'), or a shorter representative form when the full construction is long or has many variants>",
                "definition": "<1 or 2 sentences explaining when and why to use this grammar pattern, e.g. 'Utilisez [〜ことがある] lorsque vous voulez dire que vous faites parfois ou occasionnellement quelque chose.'>",
                "construction": "<the full grammar construction pattern, e.g. 'V-る / V-ない + こともある'>"
              },
              "vocabulary": [
                {
                  "word": "<word exactly as provided>",
                  "dictionaryForm": "<dictionary/plain form — for conjugated verbs or adjectives; same as word if already in dictionary form>",
                  "reading": "<hiragana reading of the DICTIONARY FORM if it contains kanji; null otherwise>",
                  "partOfSpeech": "<one of: VERB_TRANSITIVE, VERB_INTRANSITIVE, VERB_SURU, ADJ_I, ADJ_NA, NOUN, ADVERB, EXPRESSION, OTHER>",
                  "definition": "<meaning of the DICTIONARY FORM specifically in the context of the given sentence>"
                },
                { "...": "<one entry per requested word>" }
              ]
            }
            Rules:
            - vocabulary must contain ONLY the words explicitly requested, nothing more.
            - For conjugated verbs or inflected adjectives: always use the dictionary form for both "reading" and "definition",
              not the conjugated form as it appears in the sentence.
              Example: 食べました → dictionaryForm: 食べる, reading: たべる, definition: manger (and NOT: avoir mangé).
            - definitions must reflect the word's meaning in the given sentence context, not its general meaning.
            - partOfSpeech rules:
                * For verbs: use VERB_TRANSITIVE (他動詞) if the verb takes a direct object, VERB_INTRANSITIVE (自動詞) otherwise.
                * Use VERB_SURU for verbal nouns that combine with する (e.g. 勉強, 説明, 運動).
                * For adjectives: use ADJ_I for い-adjectives, ADJ_NA for な-adjectives.
                * Use NOUN for common nouns, ADVERB for adverbs, EXPRESSION for set phrases or idiomatic expressions.
                * Use OTHER for anything else (conjunctions, counters, etc.).
            - grammar rules:
                * If a grammar point is provided, fill the grammar object with title, definition, and construction.
                * If NO grammar point is provided, grammar MUST be null — do not invent or infer one.
            - imagePrompt must be in English, vivid, and suitable for generative AI image models.
            - Respond with the JSON object only, no markdown, no extra text.
            """)
    @UserMessage("""
            Sentence: {sentence}
            {#if grammarPoint && !grammarPoint.isEmpty()}Grammar point to explain: {grammarPoint}{:else}No grammar point — grammar field MUST be null.{/if}
            Vocabulary words to include: {vocabularyWords}
            """)
    AnkiCard generateCard(
            @V("sentence") String sentence,
            @V("grammarPoint") String grammarPoint,
            @V("vocabularyWords") List<String> vocabularyWords
    );
}
