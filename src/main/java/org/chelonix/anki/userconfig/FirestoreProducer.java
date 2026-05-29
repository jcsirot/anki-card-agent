package org.chelonix.anki.userconfig;

import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.FirestoreOptions;
import io.quarkus.arc.profile.IfBuildProfile;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.util.Optional;

/**
 * CDI producer for a {@link Firestore} instance.
 * Only active under the {@code prod} Quarkus profile.
 */
@ApplicationScoped
@IfBuildProfile("prod")
public class FirestoreProducer {

    @ConfigProperty(name = "quarkus.google.cloud.project-id")
    Optional<String> projectId;

    @Produces
    @ApplicationScoped
    public Firestore firestore() {
        FirestoreOptions.Builder builder = FirestoreOptions.getDefaultInstance().toBuilder();
        projectId.ifPresent(builder::setProjectId);
        return builder.build().getService();
    }
}
