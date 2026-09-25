package org.chelonix.anki.resource;

import io.quarkus.security.identity.SecurityIdentity;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.chelonix.anki.feature.FeatureFlags;
import org.chelonix.anki.userconfig.FileUserConfigStore;
import org.jboss.logging.Logger;

@Path("/api/features")
@Produces(MediaType.APPLICATION_JSON)
public class FeatureResource {

    private static final Logger LOG = Logger.getLogger(FeatureResource.class);

    @Inject
    SecurityIdentity identity;

    @Inject
    FeatureFlags flags;

    record Features(boolean mangasEnabled) {}

    @GET
    @RolesAllowed("user")
    public Response getFeatures() {
        String userId = FileUserConfigStore.userIdFromEmail(identity.getPrincipal().getName());
        try {
            return Response.ok(new Features(flags.mangasEnabled(userId))).build();
        } catch (IllegalStateException e) {
            LOG.error("Mangas flag evaluation is unavailable", e);
            return Response.status(Response.Status.SERVICE_UNAVAILABLE)
                    .entity(java.util.Map.of("error", "Impossible de charger les fonctionnalités. Réessayez plus tard."))
                    .build();
        }
    }
}
