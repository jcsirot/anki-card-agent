package org.chelonix.anki.resource;

import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import org.chelonix.anki.anki.AddNoteParams;
import org.chelonix.anki.anki.AnkiConnectRequest;
import org.chelonix.anki.anki.AnkiNote;
import org.chelonix.anki.anki.AnkiNoteMapper;
import org.chelonix.anki.card.AnkiCard;
import org.chelonix.anki.furigana.FuriganaService;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

import java.util.List;

@Path("/api/anki")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@RolesAllowed("user")
@Tag(name = "Anki", description = "Anki integration helpers")
public class NotePayloadResource {

    @ConfigProperty(name = "anki.connect-url", defaultValue = "http://localhost:8765")
    String ankiConnectUrl;

    @ConfigProperty(name = "anki.deck-name", defaultValue = "Default")
    String deckName;

    @ConfigProperty(name = "anki.note-type", defaultValue = "Japanese Sentence Card")
    String noteType;

    @Inject
    FuriganaService furiganaService;

    record AnkiConfig(String ankiConnectUrl) {}

    @GET
    @Path("/config")
    @Operation(
        summary = "Get Anki client configuration",
        description = "Returns the AnkiConnect URL that the browser should use to send notes directly"
    )
    public AnkiConfig getConfig() {
        return new AnkiConfig(ankiConnectUrl);
    }

    @POST
    @Path("/note-payload")
    @Operation(
        summary = "Build AnkiConnect addNote payload",
        description = "Converts an AnkiCard into the full AnkiConnect JSON payload ready to POST from the browser"
    )
    public AnkiConnectRequest<AddNoteParams> buildNotePayload(AnkiCard card) {
        String sentenceWithFurigana = furiganaService.annotate(card.sentence());
        var fields = AnkiNoteMapper.toFields(card, sentenceWithFurigana);
        var note   = new AnkiNote(deckName, noteType, fields, List.of());
        return new AnkiConnectRequest<>("addNote", new AddNoteParams(note));
    }
}
