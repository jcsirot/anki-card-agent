package org.chelonix.anki.resource;

import jakarta.annotation.security.RolesAllowed;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import io.quarkus.security.identity.SecurityIdentity;
import org.chelonix.anki.analysis.MorphologicalAnalyzer;
import org.chelonix.anki.anki.AddNoteParams;
import org.chelonix.anki.anki.AnkiConnectRequest;
import org.chelonix.anki.anki.AnkiNote;
import org.chelonix.anki.anki.AnkiNoteMapper;
import org.chelonix.anki.anki.AnkiFields;
import org.chelonix.anki.anki.CreateModelParams;
import org.chelonix.anki.anki.UpdateModelStylingParams;
import org.chelonix.anki.anki.UpdateModelTemplatesParams;
import org.chelonix.anki.agent.GrammarDiagramSanitizer;
import org.chelonix.anki.card.AnkiCard;
import org.chelonix.anki.card.GrammarSection;
import org.chelonix.anki.userconfig.FileUserConfigStore;
import org.chelonix.anki.userconfig.UserConfigStore;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

@Path("/api/anki")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@RolesAllowed("user")
@Tag(name = "Anki", description = "Anki integration helpers")
public class NotePayloadResource {

  public static final String CARD_1 = "Card 1";

  @ConfigProperty(name = "anki.connect-url", defaultValue = "http://localhost:8765")
    String ankiConnectUrl;

    @ConfigProperty(name = "anki.deck-name", defaultValue = "Default")
    String defaultDeckName;

    @ConfigProperty(name = "anki.note-type", defaultValue = "Japanese Sentence Card")
    String noteType;

    @Inject
    MorphologicalAnalyzer morphologicalAnalyzer;

    @Inject
    Instance<UserConfigStore> userConfigStore;

    @Inject
    SecurityIdentity identity;

    record AnkiConfig(String ankiConnectUrl, String noteType) {}

    @GET
    @Path("/config")
    @Operation(
        summary = "Get Anki client configuration",
        description = "Returns the AnkiConnect URL that the browser should use to send notes directly"
    )
    public AnkiConfig getConfig() {
        return new AnkiConfig(ankiConnectUrl, noteType);
    }

    @POST
    @Path("/note-payload")
    @Operation(
        summary = "Build AnkiConnect addNote payload",
        description = "Converts an AnkiCard into the full AnkiConnect JSON payload ready to POST from the browser"
    )
    public AnkiConnectRequest<AddNoteParams> buildNotePayload(AnkiCard card) {
        String userId       = FileUserConfigStore.userIdFromEmail(identity.getPrincipal().getName());
        String userDeckName = userConfigStore.get().load(userId).deckName();
        String effectiveDeck = (userDeckName != null && !userDeckName.isBlank()) ? userDeckName : defaultDeckName;
        String sentenceWithFurigana = morphologicalAnalyzer.annotateAnki(card.sentence());
        var fields = AnkiNoteMapper.toFields(withValidatedDiagram(card), sentenceWithFurigana);
        var note   = new AnkiNote(effectiveDeck, noteType, fields, List.of());
        return new AnkiConnectRequest<>("addNote", new AddNoteParams(note));
    }

    /**
     * Re-validates the grammar diagram of a card coming from the browser.
     * <p>
     * The card posted here is not necessarily the one the server generated: the UI lets the user edit
     * the diagram as raw HTML before sending. {@code constructionHtml} is the one field inserted into
     * the note without escaping, so it is checked again here rather than trusted. A fragment that does
     * not validate is dropped, and the mapper falls back to the plain-text construction.
     */
    private static AnkiCard withValidatedDiagram(AnkiCard card) {
        var grammar = card.grammar();
        if (grammar == null || grammar.constructionHtml() == null || grammar.constructionHtml().isBlank()) {
            return card;
        }
        String validated = GrammarDiagramSanitizer.sanitize(grammar.constructionHtml());
        if (validated.equals(grammar.constructionHtml())) return card;

        return new AnkiCard(
                card.sentence(),
                card.translation(),
                card.imagePrompt(),
                new GrammarSection(grammar.title(), grammar.definition(), grammar.construction(),
                        validated.isBlank() ? null : validated),
                card.vocabulary());
    }

    @GET
    @Path("/model-payload")
    @Operation(
        summary = "Build AnkiConnect createModel payload",
        description = "Returns the full AnkiConnect payload to create the note type with its fields and card templates"
    )
    public AnkiConnectRequest<CreateModelParams> buildModelPayload() {
        var params = new CreateModelParams(
                noteType,
                List.of(AnkiFields.SENTENCE, AnkiFields.SENTENCE_WITH_FURIGANA, AnkiFields.TRANSLATION,
                        AnkiFields.IMAGE, AnkiFields.GRAMMAR_POINT, AnkiFields.GRAMMAR_DEFINITION,
                        AnkiFields.GRAMMAR_CONSTRUCTION, AnkiFields.VOCABULARY),
                readResource("anki-templates/style.css"),
                List.of(Map.of(
                        "Name", CARD_1,
                        "Front", readResource("anki-templates/front.html"),
                        "Back",  readResource("anki-templates/back.html")
                ))
        );
        return new AnkiConnectRequest<>("createModel", params);
    }

    record TemplateHashes(String front, String back, String css) {}

    record TemplateUpdatePayloads(
            AnkiConnectRequest<UpdateModelTemplatesParams> updateTemplates,
            AnkiConnectRequest<UpdateModelStylingParams> updateStyling) {}

    @GET
    @Path("/template-hashes")
    @Operation(
        summary = "SHA-256 hashes of the server-side Anki templates",
        description = "Returns hex SHA-256 of front.html, back.html and style.css so the browser can detect whether the Anki note type templates are out of date without downloading the full payloads"
    )
    public TemplateHashes getTemplateHashes() {
        return new TemplateHashes(
                sha256hex(readResource("anki-templates/front.html")),
                sha256hex(readResource("anki-templates/back.html")),
                sha256hex(readResource("anki-templates/style.css"))
        );
    }

    @GET
    @Path("/template-update-payloads")
    @Operation(
        summary = "Build AnkiConnect updateModelTemplates + updateModelStyling payloads",
        description = "Returns the two AnkiConnect payloads needed to update the note type templates and CSS to the current server-side versions"
    )
    public TemplateUpdatePayloads buildTemplateUpdatePayloads() {
        String front = readResource("anki-templates/front.html");
        String back  = readResource("anki-templates/back.html");
        String css   = readResource("anki-templates/style.css");

        var updateTemplates = new AnkiConnectRequest<>("updateModelTemplates",
                new UpdateModelTemplatesParams(
                        new UpdateModelTemplatesParams.Model(
                                noteType,
                                Map.of(CARD_1, Map.of("Front", front, "Back", back))
                        )));

        var updateStyling = new AnkiConnectRequest<>("updateModelStyling",
                new UpdateModelStylingParams(
                        new UpdateModelStylingParams.Model(noteType, css)
                ));

        return new TemplateUpdatePayloads(updateTemplates, updateStyling);
    }

    private static String sha256hex(String content) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(content.strip().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }

    private static String readResource(String path) {
        try (InputStream is = Thread.currentThread().getContextClassLoader().getResourceAsStream(path)) {
            if (is == null) throw new IllegalStateException("Resource not found: " + path);
            return new String(is.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
