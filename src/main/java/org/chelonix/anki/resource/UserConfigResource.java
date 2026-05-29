package org.chelonix.anki.resource;

import jakarta.annotation.security.RolesAllowed;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import io.quarkus.security.identity.SecurityIdentity;
import org.chelonix.anki.userconfig.FileUserConfigStore;
import org.chelonix.anki.userconfig.UserConfig;
import org.chelonix.anki.userconfig.UserConfigStore;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

@Path("/api/user/config")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@RolesAllowed("user")
@Tag(name = "User", description = "User-specific configuration")
public class UserConfigResource {

    @Inject
    Instance<UserConfigStore> store;

    @Inject
    SecurityIdentity identity;

    @GET
    @Operation(summary = "Get current user configuration")
    public UserConfig getConfig() {
        return store.get().load(userId());
    }

    @PUT
    @Operation(summary = "Save current user configuration")
    public UserConfig saveConfig(UserConfig config) {
        store.get().save(userId(), config);
        return config;
    }

    private String userId() {
        String email = identity.getPrincipal().getName();
        return FileUserConfigStore.userIdFromEmail(email);
    }
}
