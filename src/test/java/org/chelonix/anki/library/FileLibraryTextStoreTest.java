package org.chelonix.anki.library;

import com.fasterxml.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.lang.reflect.Field;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FileLibraryTextStoreTest {

    @TempDir
    Path tempDir;

    FileLibraryTextStore store;

    @BeforeEach
    void setUp() throws Exception {
        store = new FileLibraryTextStore();
        setField(store, "libraryDir", tempDir.toString());
        setField(store, "objectMapper", JsonMapper.builder().findAndAddModules().build());
    }

    @Test
    void createAndListByOwner_returnsSavedText() {
        String ownerId = "owner-a";
        LibraryText created = store.create(ownerId, new NewLibraryText(
                "Titre A",
                List.of("roman", "jp"),
                "Contenu A",
                "text/plain"
        ));

        List<LibraryText> texts = store.listByOwner(ownerId);
        assertEquals(1, texts.size());
        assertEquals(created.id(), texts.get(0).id());
        assertEquals("Titre A", texts.get(0).title());
        assertEquals(List.of("roman", "jp"), texts.get(0).tags());
        assertEquals("Contenu A", texts.get(0).content());
        assertNotNull(texts.get(0).createdAt());
    }

    @Test
    void listByOwner_isIsolatedPerOwner() {
        store.create("owner-a", new NewLibraryText("A1", List.of(), "one", "text/plain"));
        store.create("owner-b", new NewLibraryText("B1", List.of(), "two", "text/plain"));

        assertEquals(1, store.listByOwner("owner-a").size());
        assertEquals("A1", store.listByOwner("owner-a").get(0).title());
        assertEquals(1, store.listByOwner("owner-b").size());
        assertEquals("B1", store.listByOwner("owner-b").get(0).title());
    }

    @Test
    void listByOwner_returnsNewestFirst() {
        String ownerId = "owner-a";
        store.create(ownerId, new NewLibraryText("old", List.of(), "old-content", "text/plain"));
        store.create(ownerId, new NewLibraryText("new", List.of(), "new-content", "text/plain"));

        List<LibraryText> texts = store.listByOwner(ownerId);
        assertEquals(2, texts.size());
        Instant first = texts.get(0).createdAt();
        Instant second = texts.get(1).createdAt();
        assertTrue(first.equals(second) || first.isAfter(second));
        assertEquals("new", texts.get(0).title());
    }

    @Test
    void countAndDeleteByOwnerAndId_workAsExpected() {
        String ownerId = "owner-a";
        LibraryText first = store.create(ownerId, new NewLibraryText("one", List.of(), "1", "text/plain"));
        LibraryText second = store.create(ownerId, new NewLibraryText("two", List.of(), "2", "text/plain"));

        assertEquals(2, store.countByOwner(ownerId));
        assertTrue(store.deleteByOwnerAndId(ownerId, first.id()));
        assertEquals(1, store.countByOwner(ownerId));
        assertFalse(store.deleteByOwnerAndId(ownerId, first.id()));
        assertTrue(store.deleteByOwnerAndId(ownerId, second.id()));
        assertEquals(0, store.countByOwner(ownerId));
    }

    private static void setField(Object target, String fieldName, Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(fieldName);
        field.setAccessible(true);
        field.set(target, value);
    }
}
