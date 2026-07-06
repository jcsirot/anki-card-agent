package org.chelonix.anki.dictionary;

import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

import java.util.List;

@Path("/api/dictionary")
@Produces(MediaType.APPLICATION_JSON)
@RolesAllowed("user")
@Tag(name = "Dictionary", description = "JMDict Japanese dictionary lookup")
public class DictionaryResource {

    @Inject
    JMDictService dictService;

    @GET
    @Path("/lookup")
    @Operation(summary = "Look up a word in JMDict, with optional reading fallback")
    public Response lookup(
            @QueryParam("word")    @Parameter(description = "Japanese word to look up") String word,
            @QueryParam("reading") @Parameter(description = "Hiragana reading used as fallback if word yields no result") String reading) {
        if (word == null || word.isBlank()) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity("{\"error\":\"word parameter is required\"}")
                    .build();
        }
        List<DictionaryEntry> entries = dictService.lookup(word, reading);
        return Response.ok(entries).build();
    }
}
