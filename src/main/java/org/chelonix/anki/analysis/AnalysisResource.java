package org.chelonix.anki.analysis;

import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

import java.util.List;

/**
 * Morphological analysis resource for Japanese sentences. Provides endpoints for tokenization
 * and furigana annotation.
 */
@Path("/api/analyze")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@RolesAllowed("user")
@Tag(name = "Analysis", description = "Japanese morphological analysis")
public class AnalysisResource {

    @Inject
    MorphologicalAnalyzer analyzer;

    record AnalysisRequest(String sentence) {}

    @POST
    @Operation(
        summary = "Tokenize a Japanese sentence",
        description = "Performs morphological analysis using Kuromoji IPAdic and returns the list of tokens"
    )
    public List<Token> analyze(AnalysisRequest request) {
        return analyzer.analyze(request.sentence());
    }

    @POST
    @Path("/furigana")
    @Produces(MediaType.TEXT_PLAIN)
    @Operation(
        summary = "Annotate a Japanese sentence with furigana",
        description = "Returns the sentence with furigana. Use type=ruby for HTML <ruby> tags (web UI) or type=anki for bracket notation 漢字[reading] (Anki field)."
    )
    public String furigana(
            AnalysisRequest request,
            @QueryParam("type") @DefaultValue("anki")
            @Parameter(description = "Output format: 'ruby' for HTML ruby tags, 'anki' for bracket notation") String type) {
        return "ruby".equals(type)
                ? analyzer.annotateRuby(request.sentence())
                : analyzer.annotateAnki(request.sentence());
    }
}
