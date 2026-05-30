package org.chelonix.anki.resource;

import org.chelonix.anki.agent.AnkiCardAiService;
import org.chelonix.anki.agent.GrammarDiagramAiService;
import org.chelonix.anki.card.AnkiCard;
import org.chelonix.anki.card.CardRequest;
import org.chelonix.anki.card.GrammarSection;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

@Path("/api/cards")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@RolesAllowed("user")
@Tag(name = "Anki Cards", description = "Generate Anki flashcards for Japanese learning")
public class CardResource {

    @Inject
    AnkiCardAiService aiService;

    @Inject
    GrammarDiagramAiService grammarDiagramAiService;

    @POST
    @Operation(
        summary = "Generate an Anki card",
        description = "Generates a structured Anki card from a Japanese sentence, an optional grammar point, and a list of vocabulary words. The grammar section includes a pre-rendered HTML diagram in constructionHtml. Does NOT send to Anki — use POST /api/anki/notes for that."
    )
    public AnkiCard generate(CardRequest request) {
        AnkiCard card = aiService.generateCard(
                request.sentence(),
                request.grammarPoint(),
                request.vocabularyWords()
        );
        return enrichWithDiagram(card);
    }

    private AnkiCard enrichWithDiagram(AnkiCard card) {
        if (card.grammar() == null || card.grammar().construction() == null) return card;
        try {
            String raw = grammarDiagramAiService.generateDiagram(
                    card.grammar().title(), card.grammar().construction());
            String html = GrammarDiagramResource.sanitize(raw);
            if (html == null || html.isBlank()) return card;
            var enrichedGrammar = new GrammarSection(
                    card.grammar().title(),
                    card.grammar().definition(),
                    card.grammar().construction(),
                    html
            );
            return new AnkiCard(card.sentence(), card.translation(), card.imagePrompt(),
                    enrichedGrammar, card.vocabulary());
        } catch (Exception e) {
            return card;
        }
    }
}
