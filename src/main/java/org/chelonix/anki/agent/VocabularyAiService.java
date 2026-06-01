package org.chelonix.anki.agent;

import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.V;
import io.quarkiverse.langchain4j.RegisterAiService;
import org.chelonix.anki.card.VocabularyItem;

import java.util.List;

/**
 * AI service that generates vocabulary explanations for a list of words
 * in the context of a Japanese example sentence.
 */
@RegisterAiService
public interface VocabularyAiService {

    @SystemMessage("""
            You are an expert Japanese language teacher creating vocabulary entries for Anki flashcards.
            Given a Japanese sentence and a list of words, return a JSON object with a single key "items"
            containing an array of vocabulary entries — one per requested word.
            The response MUST match this exact structure:
            {
              "items": [
                {
                  "word": "<word exactly as provided>",
                  "dictionaryForm": "<dictionary/plain form — for conjugated verbs or adjectives; same as word if already in dictionary form>",
                  "reading": "<hiragana reading of the DICTIONARY FORM if it contains kanji; null otherwise>",
                  "partOfSpeech": "<one of: VERB_TRANSITIVE, VERB_INTRANSITIVE, VERB_SURU, ADJ_I, ADJ_NA, NOUN, ADVERB, EXPRESSION, OTHER>",
                  "definition": "<meaning of the DICTIONARY FORM specifically in the context of the given sentence, in French>"
                }
              ]
            }
            Rules:
            - items must contain ONLY the words explicitly requested, nothing more.
            - For conjugated verbs or inflected adjectives: always use the dictionary form for both "reading" and "definition",
              not the conjugated form as it appears in the sentence.
              Example: 食べました → dictionaryForm: 食べる, reading: たべる, definition: manger.
            - definitions must reflect the word's meaning in the given sentence context, not its general meaning.
            - partOfSpeech rules:
                * For verbs: use VERB_TRANSITIVE (他動詞) if the verb takes a direct object, VERB_INTRANSITIVE (自動詞) otherwise.
                * Use VERB_SURU for verbal nouns that combine with する (e.g. 勉強, 説明, 運動).
                * For adjectives: use ADJ_I for い-adjectives, ADJ_NA for な-adjectives.
                * Use NOUN for common nouns, ADVERB for adverbs, EXPRESSION for set phrases or idiomatic expressions.
                * Use OTHER for anything else (conjunctions, counters, etc.).
            - Respond with the JSON object only, no markdown, no extra text.
            """)
    @UserMessage("""
            Sentence: {sentence}
            Vocabulary words to explain: {vocabularyWords}
            """)
    VocabularyResponse generateVocabulary(
            @V("sentence") String sentence,
            @V("vocabularyWords") List<String> vocabularyWords
    );

    /** Wrapper record required for LangChain4j structured output deserialization. */
    record VocabularyResponse(List<VocabularyItem> items) {}
}
