package org.chelonix.anki.reader;

import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.chelonix.anki.analysis.MorphologicalAnalyzer;
import org.chelonix.anki.analysis.Token;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

@Path("/api/reader")
@Produces(MediaType.APPLICATION_JSON)
@RolesAllowed("user")
@Tag(name = "Reader", description = "Japanese text reader")
public class ReaderResource {

    private static final Pattern PARAGRAPH_SPLIT = Pattern.compile("\\n{1,}");
    private static final Pattern SENTENCE_SPLIT  = Pattern.compile("(?<=[。！？!?])");

    record UploadResponse(String id) {}

    record AnalyzedSentence(String text, List<Token> tokens) {}

    record AnalyzedParagraph(List<AnalyzedSentence> sentences) {}

    record AnalyzedDocument(String id, List<AnalyzedParagraph> paragraphs) {}

    @Inject
    TextStore textStore;

    @Inject
    MorphologicalAnalyzer analyzer;

    @POST
    @Path("/upload")
    @Consumes(MediaType.TEXT_PLAIN)
    @Operation(summary = "Upload a Japanese text for analysis")
    public Response upload(String text) {
        if (text == null || text.isBlank()) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity("{\"error\":\"Text is empty\"}")
                    .build();
        }
        String id = textStore.save(text.trim());
        return Response.ok(new UploadResponse(id)).build();
    }

    @GET
    @Path("/{id}")
    @Operation(summary = "Get morphological analysis of an uploaded text")
    public Response getAnalyzed(@PathParam("id") String id) {
        return textStore.get(id)
                .map(text -> {
                    List<AnalyzedParagraph> paragraphs = Arrays.stream(PARAGRAPH_SPLIT.split(text))
                            .map(String::trim)
                            .filter(p -> !p.isBlank())
                            .map(p -> {
                                List<AnalyzedSentence> sentences = Arrays.stream(SENTENCE_SPLIT.split(p))
                                        .map(String::trim)
                                        .filter(s -> !s.isBlank())
                                        .map(s -> new AnalyzedSentence(s, analyzer.analyze(s)))
                                        .toList();
                                return new AnalyzedParagraph(sentences);
                            })
                            .toList();
                    return Response.ok(new AnalyzedDocument(id, paragraphs)).build();
                })
                .orElse(Response.status(Response.Status.NOT_FOUND).build());
    }
}
