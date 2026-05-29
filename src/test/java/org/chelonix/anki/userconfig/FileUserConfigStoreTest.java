package org.chelonix.anki.userconfig;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class FileUserConfigStoreTest {

    @TempDir
    Path tempDir;

    FileUserConfigStore store;

    @BeforeEach
    void setUp() throws Exception {
        store = new FileUserConfigStore();
        setField(store, "configDir", tempDir.toString());
        setField(store, "objectMapper", new ObjectMapper());
    }

    // ── userIdFromEmail ───────────────────────────────────────────────────────

    @Test
    void userIdFromEmail_isDeterministic() {
        String id1 = FileUserConfigStore.userIdFromEmail("user@example.com");
        String id2 = FileUserConfigStore.userIdFromEmail("user@example.com");
        assertEquals(id1, id2);
    }

    @Test
    void userIdFromEmail_isCaseInsensitive() {
        String lower = FileUserConfigStore.userIdFromEmail("user@example.com");
        String upper = FileUserConfigStore.userIdFromEmail("USER@EXAMPLE.COM");
        assertEquals(lower, upper);
    }

    @Test
    void userIdFromEmail_isDifferentForDifferentEmails() {
        String id1 = FileUserConfigStore.userIdFromEmail("alice@example.com");
        String id2 = FileUserConfigStore.userIdFromEmail("bob@example.com");
        assertNotEquals(id1, id2);
    }

    // ── load ─────────────────────────────────────────────────────────────────

    @Test
    void load_returnsEmptyConfig_whenFileDoesNotExist() {
        UserConfig config = store.load("unknown-user");
        assertNotNull(config);
        assertNull(config.deckName());
    }

    @Test
    void load_returnsStoredConfig_afterSave() {
        String userId = "test-user-id";
        store.save(userId, new UserConfig("MyDeck"));

        UserConfig loaded = store.load(userId);
        assertEquals("MyDeck", loaded.deckName());
    }

    @Test
    void load_returnsUpdatedConfig_afterOverwrite() {
        String userId = "test-user-id";
        store.save(userId, new UserConfig("OldDeck"));
        store.save(userId, new UserConfig("NewDeck"));

        UserConfig loaded = store.load(userId);
        assertEquals("NewDeck", loaded.deckName());
    }

    // ── save ─────────────────────────────────────────────────────────────────

    @Test
    void save_createsParentDirectories() throws Exception {
        FileUserConfigStore nestedStore = new FileUserConfigStore();
        Path nestedDir = tempDir.resolve("a/b/c");
        setField(nestedStore, "configDir", nestedDir.toString());
        setField(nestedStore, "objectMapper", new ObjectMapper());

        nestedStore.save("user1", new UserConfig("Deck"));

        assertTrue(Files.exists(nestedDir));
        assertTrue(Files.exists(nestedDir.resolve("user1.json")));
    }

    @Test
    void save_writesValidJsonFile() throws IOException {
        store.save("user1", new UserConfig("MyDeck"));

        Path file = tempDir.resolve("user1.json");
        assertTrue(Files.exists(file));
        String content = Files.readString(file);
        assertTrue(content.contains("MyDeck"));
    }

    @Test
    void save_handlesNullDeckName() {
        store.save("user1", UserConfig.empty());
        UserConfig loaded = store.load("user1");
        assertNull(loaded.deckName());
    }

    // ── load with corrupted file ──────────────────────────────────────────────

    @Test
    void load_throwsUncheckedIOException_whenFileIsCorrupted() throws IOException {
        Path file = tempDir.resolve("bad-user.json");
        Files.writeString(file, "{ not valid json }");

        assertThrows(java.io.UncheckedIOException.class, () -> store.load("bad-user"));
    }

    // ── helpers ───────────────────────────────────────────────────────────────

    private static void setField(Object target, String fieldName, Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(fieldName);
        field.setAccessible(true);
        field.set(target, value);
    }
}
