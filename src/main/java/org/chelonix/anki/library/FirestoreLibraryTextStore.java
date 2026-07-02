package org.chelonix.anki.library;

import com.google.cloud.Timestamp;
import com.google.cloud.firestore.CollectionReference;
import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.Query;
import io.quarkus.arc.lookup.LookupIfProperty;
import io.quarkus.arc.profile.IfBuildProfile;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ExecutionException;

@IfBuildProfile("prod")
@LookupIfProperty(name = "anki.library.backend", stringValue = "firestore")
@ApplicationScoped
public class FirestoreLibraryTextStore implements LibraryTextStore {

    private static final String ROOT_COLLECTION = "libraryTexts";
    private static final String ITEMS_COLLECTION = "items";
    private static final String FIELD_TITLE = "title";
    private static final String FIELD_TAGS = "tags";
    private static final String FIELD_CONTENT = "content";
    private static final String FIELD_CONTENT_TYPE = "contentType";
    private static final String FIELD_CREATED_AT = "createdAt";

    @Inject
    Firestore firestore;

    @Override
    public LibraryText create(String ownerId, NewLibraryText text) {
        String textId = UUID.randomUUID().toString();
        Instant createdAt = Instant.now();
        List<String> tags = text.tags() == null ? List.of() : List.copyOf(text.tags());
        DocumentReference reference = items(ownerId).document(textId);
        try {
            reference.set(Map.of(
                    FIELD_TITLE, text.title(),
                    FIELD_TAGS, tags,
                    FIELD_CONTENT, text.content(),
                    FIELD_CONTENT_TYPE, text.contentType(),
                    FIELD_CREATED_AT, Timestamp.ofTimeSecondsAndNanos(createdAt.getEpochSecond(), createdAt.getNano())
            )).get();
            return new LibraryText(textId, text.title(), tags, text.content(), text.contentType(), createdAt);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("Interrupted while creating library text: " + textId, e);
        } catch (ExecutionException e) {
            throw new RuntimeException("Failed to create library text: " + textId, e.getCause());
        }
    }

    @Override
    public List<LibraryText> listByOwner(String ownerId) {
        try {
            return items(ownerId)
                    .orderBy(FIELD_CREATED_AT, Query.Direction.DESCENDING)
                    .get()
                    .get()
                    .getDocuments()
                    .stream()
                    .map(this::toLibraryText)
                    .toList();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("Interrupted while listing library texts for owner: " + ownerId, e);
        } catch (ExecutionException e) {
            throw new RuntimeException("Failed to list library texts for owner: " + ownerId, e.getCause());
        }
    }

    @Override
    public long countByOwner(String ownerId) {
        try {
            return items(ownerId).get().get().size();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("Interrupted while counting library texts for owner: " + ownerId, e);
        } catch (ExecutionException e) {
            throw new RuntimeException("Failed to count library texts for owner: " + ownerId, e.getCause());
        }
    }

    @Override
    public Optional<LibraryText> getByOwnerAndId(String ownerId, String textId) {
        DocumentReference reference = items(ownerId).document(textId);
        try {
            DocumentSnapshot snapshot = reference.get().get();
            if (!snapshot.exists()) {
                return Optional.empty();
            }
            return Optional.of(toLibraryText(snapshot));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("Interrupted while loading library text: " + textId, e);
        } catch (ExecutionException e) {
            throw new RuntimeException("Failed to load library text: " + textId, e.getCause());
        }
    }

    @Override
    public boolean deleteByOwnerAndId(String ownerId, String textId) {
        DocumentReference reference = items(ownerId).document(textId);
        try {
            DocumentSnapshot snapshot = reference.get().get();
            if (!snapshot.exists()) {
                return false;
            }
            reference.delete().get();
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("Interrupted while deleting library text: " + textId, e);
        } catch (ExecutionException e) {
            throw new RuntimeException("Failed to delete library text: " + textId, e.getCause());
        }
    }

    private LibraryText toLibraryText(DocumentSnapshot document) {
        Timestamp createdAt = document.getTimestamp(FIELD_CREATED_AT);
        return new LibraryText(
                document.getId(),
                document.getString(FIELD_TITLE),
                tags(document),
                document.getString(FIELD_CONTENT),
                document.getString(FIELD_CONTENT_TYPE),
                createdAt != null ? createdAt.toDate().toInstant() : Instant.EPOCH
        );
    }

    @SuppressWarnings("unchecked")
    private List<String> tags(DocumentSnapshot document) {
        List<?> rawTags = document.get(FIELD_TAGS, List.class);
        if (rawTags == null) {
            return List.of();
        }
        return rawTags.stream().map(String::valueOf).toList();
    }

    private CollectionReference items(String ownerId) {
        return firestore.collection(ROOT_COLLECTION).document(ownerId).collection(ITEMS_COLLECTION);
    }
}
