package org.chelonix.anki.resource;

import org.chelonix.anki.agent.GrammarAiService;
import org.chelonix.anki.agent.GrammarDiagramAiService;
import org.chelonix.anki.agent.GrammarDiagramSanitizer;
import org.chelonix.anki.agent.TranslationAiService;
import org.chelonix.anki.agent.VocabularyAiService;
import org.chelonix.anki.card.AnkiCard;
import org.chelonix.anki.card.CardRequest;
import org.chelonix.anki.card.GrammarSection;
import org.chelonix.anki.card.VocabularyItem;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.context.ManagedExecutor;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;
import org.jboss.logging.Logger;

import java.util.List;
import java.util.concurrent.CompletableFuture;

@Path("/api/cards")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@RolesAllowed("user")
@Tag(name = "Anki Cards", description = "Generate Anki flashcards for Japanese learning")
public class CardResource {

    private static final Logger LOG = Logger.getLogger(CardResource.class);

    @Inject ManagedExecutor     executor;
    @Inject TranslationAiService    translationService;
    @Inject VocabularyAiService     vocabularyService;
    @Inject GrammarAiService        grammarService;
    @Inject GrammarDiagramAiService grammarDiagramService;

    @POST
    @Operation(
        summary = "Generate an Anki card",
        description = "Generates a structured Anki card from a Japanese sentence, an optional grammar point, and a list of vocabulary words. Translation, vocabulary and grammar+diagram are generated in parallel. Does NOT send to Anki — use POST /api/anki/notes for that."
    )
    public AnkiCard generate(CardRequest request) {
        String sentence     = request.sentence();
        String grammarPoint = request.grammarPoint();
        List<String> words  = request.vocabularyWords();

        CompletableFuture<String> translationFuture = executor
                .supplyAsync(() -> translationService.translate(sentence))
                .exceptionally(e -> {
                    LOG.errorf(e, "Translation failed for sentence: %s", sentence);
                    return null;
                });

        CompletableFuture<List<VocabularyItem>> vocabFuture = executor
                .supplyAsync(() -> {
                    if (words == null || words.isEmpty()) return List.<VocabularyItem>of();
                    return vocabularyService.generateVocabulary(sentence, words).items();
                })
                .exceptionally(e -> {
                    LOG.errorf(e, "Vocabulary generation failed for sentence: %s", sentence);
                    return List.of();
                });

        // Grammar + diagram chained so the diagram starts as soon as grammar is done
        CompletableFuture<GrammarSection> grammarFuture;
        if (grammarPoint == null || grammarPoint.isBlank()) {
            grammarFuture = CompletableFuture.completedFuture(null);
        } else {
            grammarFuture = executor
                    .supplyAsync(() -> toGrammarSection(grammarService.generateGrammar(sentence, grammarPoint)))
                    .thenApplyAsync(this::enrichWithDiagram, executor)
                    .exceptionally(e -> {
                        LOG.errorf(e, "Grammar generation failed for point: %s", grammarPoint);
                        return null;
                    });
        }

        CompletableFuture.allOf(translationFuture, vocabFuture, grammarFuture).join();

        return new AnkiCard(
                sentence,
                translationFuture.join(),
                null,
                grammarFuture.join(),
                vocabFuture.join()
        );
    }

    /**
     * Widens the AI response into the domain record. {@code constructionHtml} is left null on purpose:
     * it is filled by {@link #enrichWithDiagram} from validated output only.
     */
    private static GrammarSection toGrammarSection(GrammarAiService.GrammarResponse response) {
        if (response == null) return null;
        return new GrammarSection(response.title(), response.definition(), response.construction());
    }

    private GrammarSection enrichWithDiagram(GrammarSection grammar) {
        if (grammar == null || grammar.construction() == null) return grammar;
        try {
            String raw  = grammarDiagramService.generateDiagram(grammar.title(), grammar.construction());
            String html = GrammarDiagramSanitizer.sanitize(raw);
            if (html == null || html.isBlank()) return grammar;
            return new GrammarSection(grammar.title(), grammar.definition(), grammar.construction(), html);
        } catch (Exception e) {
            LOG.errorf(e, "Grammar diagram generation failed for: %s", grammar.construction());
            return grammar;
        }
    }
}
