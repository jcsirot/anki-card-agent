package org.chelonix.anki.resource;

import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import org.chelonix.anki.agent.GrammarDiagramAiService;
import org.chelonix.anki.agent.GrammarDiagramSanitizer;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

@Path("/api/grammar")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@RolesAllowed("user")
@Tag(name = "Grammar", description = "Grammar diagram generation")
public class GrammarDiagramResource {

    @Inject
    GrammarDiagramAiService diagramService;

    record DiagramRequest(String title, String construction) {}
    record DiagramResponse(String html) {}

    @POST
    @Path("/diagram")
    @Operation(
        summary = "Generate a grammar construction diagram",
        description = "Generates an HTML diagram fragment for a grammar construction pattern using the jp-* component system"
    )
    public DiagramResponse generate(DiagramRequest request) {
        String raw = diagramService.generateDiagram(request.title(), request.construction());
        return new DiagramResponse(GrammarDiagramSanitizer.sanitize(raw));
    }
}
