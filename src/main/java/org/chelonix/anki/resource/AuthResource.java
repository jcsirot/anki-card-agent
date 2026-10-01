package org.chelonix.anki.resource;

import io.quarkus.security.identity.SecurityIdentity;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

@Path("/api/auth")
@Produces(MediaType.APPLICATION_JSON)
@Tag(name = "Auth", description = "Authentication status")
public class AuthResource {

    @Inject
    SecurityIdentity identity;

    record UserInfo(String email, String picture) {}

    @GET
    @Path("/me")
    @RolesAllowed("user")
    @Operation(
        summary = "Get current user",
        description = "Returns the authenticated user's email and optional profile picture. Use with redirect:'manual' in fetch to detect unauthenticated state (opaqueredirect = not logged in)."
    )
    public UserInfo me() {
        String picture = null;
        if (identity.getPrincipal() instanceof JsonWebToken token) {
            Object claim = token.getClaim("picture");
            if (claim instanceof String value && !value.isBlank()) {
                picture = value;
            }
        }
        return new UserInfo(identity.getPrincipal().getName(), picture);
    }
}
