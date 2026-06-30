package org.chelonix.anki.resource;

import io.quarkus.security.identity.SecurityIdentity;
import jakarta.annotation.security.RolesAllowed;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import org.chelonix.anki.library.LibraryText;
import org.chelonix.anki.library.LibraryTextStore;
import org.chelonix.anki.userconfig.FileUserConfigStore;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

import java.time.Instant;
import java.util.List;

@Path("/api/library/texts")
@Produces(MediaType.APPLICATION_JSON)
@RolesAllowed("user")
@Tag(name = "Library", description = "User library texts")
public class LibraryResource {

    record LibraryTextSummary(String id, String title, List<String> tags, Instant createdAt) {}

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

    private String ownerId() {
        String email = identity.getPrincipal().getName();
        return FileUserConfigStore.userIdFromEmail(email);
    }

    private LibraryTextSummary toSummary(LibraryText text) {
        return new LibraryTextSummary(text.id(), text.title(), text.tags(), text.createdAt());
    }
}
