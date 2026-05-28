package org.chelonix.anki.security;

import io.quarkus.oidc.IdTokenCredential;
import io.quarkus.security.identity.AuthenticationRequestContext;
import io.quarkus.security.identity.SecurityIdentity;
import io.quarkus.security.identity.SecurityIdentityAugmentor;
import io.quarkus.security.runtime.QuarkusSecurityIdentity;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.util.List;
import java.util.Optional;

/**
 * Grants the "user" role to identities whose email is in the {@code anki.allowed-emails} list.
 * Identities without an OIDC token (e.g. @TestSecurity in tests) are passed through unchanged.
 */
@ApplicationScoped
public class EmailAllowlistAugmentor implements SecurityIdentityAugmentor {

    @ConfigProperty(name = "anki.allowed-emails")
    Optional<List<String>> allowedEmails;

    @Override
    public Uni<SecurityIdentity> augment(SecurityIdentity identity, AuthenticationRequestContext context) {
        if (identity.isAnonymous()) {
            return Uni.createFrom().item(identity);
        }
        // No OIDC token means this is a non-OIDC identity (e.g. @TestSecurity) — leave it unchanged
        if (identity.getCredential(IdTokenCredential.class) == null) {
            return Uni.createFrom().item(identity);
        }
        String email = identity.getPrincipal().getName(); // email claim, via principal-claim=email
        List<String> emails = allowedEmails.orElse(List.of());
        boolean allowed = emails.stream()
                .anyMatch(e -> e.trim().equalsIgnoreCase(email));
        if (allowed) {
            return Uni.createFrom().item(
                    QuarkusSecurityIdentity.builder(identity).addRole("user").build()
            );
        }
        return Uni.createFrom().item(identity);
    }
}
