package org.chelonix.anki.analysis;

import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

import java.util.List;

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
}
