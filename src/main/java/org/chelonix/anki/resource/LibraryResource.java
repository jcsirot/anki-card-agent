package org.chelonix.anki.resource;

import io.quarkus.security.identity.SecurityIdentity;
import jakarta.annotation.security.RolesAllowed;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.WebApplicationException;
import org.chelonix.anki.library.LibraryText;
import org.chelonix.anki.library.LibraryTextStore;
import org.chelonix.anki.library.NewLibraryText;
import org.chelonix.anki.userconfig.FileUserConfigStore;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Path("/api/library/texts")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@RolesAllowed("user")
@Tag(name = "Library", description = "User library texts")
public class LibraryResource {

    private static final int MAX_TEXTS_PER_USER = 50;
    private static final int MAX_CONTENT_BYTES = 1_048_576; // 1 MiB
    private static final String CONTENT_TYPE_TEXT_PLAIN = "text/plain";

    record CreateLibraryTextRequest(String title, List<String> tags, String content, String contentType) {}
    record LibraryTextSummary(String id, String title, List<String> tags, Instant createdAt) {}
    record LibraryTextDetails(String id, String title, List<String> tags, String content, String contentType, Instant createdAt) {}
    record ErrorResponse(String error) {}

    @Inject
    Instance<LibraryTextStore> store;

    @Inject
    SecurityIdentity identity;

    @GET
    @Operation(summary = "List current user's library texts")
    public List<LibraryTextSummary> listTexts() {
        return store.get().listByOwner(ownerId()).stream()
                .map(this::toSummary)
                .toList();
    }

    @GET
    @Path("/{id}")
    @Operation(summary = "Get one text from current user's library")
    public LibraryTextDetails getText(@PathParam("id") String id) {
        return store.get().getByOwnerAndId(ownerId(), id)
                .map(this::toDetails)
                .orElseThrow(this::notFound);
    }

    @DELETE
    @Path("/{id}")
    @Operation(summary = "Delete one text from current user's library")
    public Response deleteText(@PathParam("id") String id) {
        boolean deleted = store.get().deleteByOwnerAndId(ownerId(), id);
        if (!deleted) {
            throw notFound();
        }
        return Response.noContent().build();
    }

    @POST
    @Operation(summary = "Create a text in current user's library")
    public LibraryTextSummary createText(CreateLibraryTextRequest request) {
        String ownerId = ownerId();
        validateRequest(request, ownerId);

        LibraryText created = store.get().create(ownerId, new NewLibraryText(
                sanitizeTitle(request.title()),
                normalizeTags(request.tags()),
                request.content().trim(),
                CONTENT_TYPE_TEXT_PLAIN
        ));
        return toSummary(created);
    }

    private String ownerId() {
        String email = identity.getPrincipal().getName();
        return FileUserConfigStore.userIdFromEmail(email);
    }

    private LibraryTextSummary toSummary(LibraryText text) {
        return new LibraryTextSummary(text.id(), text.title(), text.tags(), text.createdAt());
    }

    private LibraryTextDetails toDetails(LibraryText text) {
        return new LibraryTextDetails(
                text.id(),
                text.title(),
                text.tags(),
                text.content(),
                text.contentType(),
                text.createdAt()
        );
    }

    private void validateRequest(CreateLibraryTextRequest request, String ownerId) {
        if (request == null) {
            throw badRequest("Requête invalide.");
        }
        if (request.content() == null || request.content().trim().isEmpty()) {
            throw badRequest("Le contenu est obligatoire.");
        }
        if (!CONTENT_TYPE_TEXT_PLAIN.equals(normalizeContentType(request.contentType()))) {
            throw badRequest("Le type de contenu doit être text/plain.");
        }

        int contentSize = request.content().getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
        if (contentSize > MAX_CONTENT_BYTES) {
            throw new WebApplicationException(
                    Response.status(Response.Status.REQUEST_ENTITY_TOO_LARGE)
                            .entity(new ErrorResponse("Le texte dépasse la taille maximale de 1 Mo."))
                            .build()
            );
        }

        long count = store.get().countByOwner(ownerId);
        if (count >= MAX_TEXTS_PER_USER) {
            throw new WebApplicationException(
                    Response.status(Response.Status.CONFLICT)
                            .entity(new ErrorResponse("La bibliothèque est limitée à 50 textes."))
                            .build()
            );
        }
    }

    private WebApplicationException badRequest(String message) {
        return new WebApplicationException(
                Response.status(Response.Status.BAD_REQUEST)
                        .entity(new ErrorResponse(message))
                        .build()
        );
    }

    private WebApplicationException notFound() {
        return new WebApplicationException(
                Response.status(Response.Status.NOT_FOUND)
                        .entity(new ErrorResponse("Texte introuvable."))
                        .build()
        );
    }

    private String sanitizeTitle(String title) {
        if (title == null || title.trim().isEmpty()) {
            return "Sans titre";
        }
        return title.trim();
    }

    private List<String> normalizeTags(List<String> tags) {
        if (tags == null) {
            return List.of();
        }
        Set<String> normalized = new LinkedHashSet<>();
        for (String tag : tags) {
            if (tag == null) continue;
            String trimmed = tag.trim();
            if (!trimmed.isEmpty()) {
                normalized.add(trimmed);
            }
        }
        return List.copyOf(normalized);
    }

    private String normalizeContentType(String contentType) {
        if (contentType == null) return "";
        return contentType.trim().toLowerCase(Locale.ROOT);
    }
}
