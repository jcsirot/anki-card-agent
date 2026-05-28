package org.chelonix.anki.resource;

import org.chelonix.anki.agent.AnkiCardAiService;
import org.chelonix.anki.card.AnkiCard;
import org.chelonix.anki.card.CardRequest;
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

    @POST
    @Operation(
        summary = "Generate an Anki card",
        description = "Generates a structured Anki card from a Japanese sentence, an optional grammar point, and a list of vocabulary words. Does NOT send to Anki — use POST /api/anki/notes for that."
    )
    public AnkiCard generate(CardRequest request) {
        return aiService.generateCard(
                request.sentence(),
                request.grammarPoint(),
                request.vocabularyWords()
        );
    }
}
