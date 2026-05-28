package org.chelonix.anki.resource;

import io.quarkus.oidc.OidcSession;
import jakarta.annotation.security.RolesAllowed;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.core.Response;
import io.smallrye.mutiny.Uni;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

import java.net.URI;

@Path("/logout")
@Tag(name = "Auth", description = "Authentication status")
public class LogoutResource {

    // Use Instance<> so the injection is optional when OIDC is disabled (e.g. in %test profile)
    @Inject
    Instance<OidcSession> oidcSession;

    @GET
    @RolesAllowed("user")
    @Operation(summary = "Logout", description = "Invalidates the current OIDC session and redirects to the home page")
    public Uni<Response> logout() {
        if (oidcSession.isResolvable()) {
            // OidcSession.logout() clears the local session cookie.
            // Google does not advertise end_session_endpoint, so no RP-Initiated Logout is attempted.
            return oidcSession.get().logout()
                    .map(v -> Response.seeOther(URI.create("/")).build());
        }
        return Uni.createFrom().item(Response.seeOther(URI.create("/")).build());
    }
}
