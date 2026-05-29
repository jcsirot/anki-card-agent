package org.chelonix.anki.userconfig;

import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.Firestore;
import io.quarkus.arc.lookup.LookupIfProperty;
import io.quarkus.arc.profile.IfBuildProfile;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.Map;
import java.util.concurrent.ExecutionException;

/**
 * {@link UserConfigStore} implementation backed by Google Cloud Firestore.
 *
 * <p>Active when {@code anki.user-config.backend=firestore} (prod profile).
 * Documents are stored in the {@code userConfigs} collection, keyed by {@code userId}.
 */
@IfBuildProfile("prod")
@LookupIfProperty(name = "anki.user-config.backend", stringValue = "firestore")
@ApplicationScoped
public class FirestoreUserConfigStore implements UserConfigStore {

    private static final String COLLECTION = "userConfigs";
    private static final String FIELD_DECK_NAME = "deckName";

    @Inject
    Firestore firestore;

    @Override
    public UserConfig load(String userId) {
        try {
            DocumentSnapshot doc = ref(userId).get().get();
            if (!doc.exists()) {
                return UserConfig.empty();
            }
            String deckName = doc.getString(FIELD_DECK_NAME);
            return new UserConfig(deckName);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("Interrupted while loading user config: " + userId, e);
        } catch (ExecutionException e) {
            throw new RuntimeException("Failed to load user config: " + userId, e.getCause());
        }
    }

    @Override
    public void save(String userId, UserConfig config) {
        try {
            ref(userId).set(Map.of(FIELD_DECK_NAME, config.deckName() != null ? config.deckName() : "")).get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("Interrupted while saving user config: " + userId, e);
        } catch (ExecutionException e) {
            throw new RuntimeException("Failed to save user config: " + userId, e.getCause());
        }
    }

    private DocumentReference ref(String userId) {
        return firestore.collection(COLLECTION).document(userId);
    }
}
