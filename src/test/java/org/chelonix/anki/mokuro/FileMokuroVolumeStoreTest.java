package org.chelonix.anki.mokuro;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FileMokuroVolumeStoreTest {

    @TempDir
    Path temporaryDirectory;

    private FileMokuroVolumeStore store;
    private byte[] mokuro;

    @BeforeEach
    void setUp() {
        store = new FileMokuroVolumeStore();
        store.storageDirectory = temporaryDirectory.toString();
        store.quotaBytes = 1_000_000;
        store.objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
        mokuro = """
                {
                  "title": "Volume 1",
                  "volume": "vol1",
                  "pages": [
                    {
                      "img_path": "image1.jpg",
                      "img_width": 800,
                      "img_height": 1200,
                      "blocks": []
                    }
                  ]
                }
                """.getBytes(StandardCharsets.UTF_8);
    }

    @Test
    void storesAndReadsVolumeWhilePreservingVolumeDirectory() throws IOException {
        MokuroVolume volume = uploadVolume("alice");

        assertEquals("vol1", volume.volume());
        assertEquals(1, volume.pageCount());
        assertEquals("Volume 1", volume.title());
        assertEquals(MokuroVolumeSupport.sha256Hex(mokuro), volume.mokuroSha256());
        assertEquals("image-bytes", new String(store.openFile("alice", volume.id(), "vol1/image1.jpg").readAllBytes(), StandardCharsets.UTF_8));
        assertEquals(mokuro.length + "image-bytes".length(), store.list("alice").usedBytes());
        assertEquals(1, store.list("alice").volumes().size());

        store.updateLastPage("alice", volume.id(), 8);
        assertEquals(0, store.get("alice", volume.id()).orElseThrow().lastPage());
    }

    @Test
    void backfillsFingerprintForExistingVolumes() throws IOException {
        MokuroVolume volume = uploadVolume("alice");
        Path metadata = temporaryDirectory.resolve("alice/volume-metadata/" + volume.id() + ".json");
        ObjectNode legacyMetadata = (ObjectNode) store.objectMapper.readTree(metadata.toFile());
        legacyMetadata.remove("mokuroSha256");
        store.objectMapper.writeValue(metadata.toFile(), legacyMetadata);

        MokuroVolume migrated = store.list("alice").volumes().getFirst();

        assertEquals(MokuroVolumeSupport.sha256Hex(mokuro), migrated.mokuroSha256());
        assertNotNull(store.objectMapper.readTree(metadata.toFile()).get("mokuroSha256"));
    }

    @Test
    void reservesQuotaAndRejectsConcurrentOverflow() {
        store.quotaBytes = mokuro.length + "image-bytes".length();
        var first = beginUpload("alice");
        assertEquals(mokuro.length + "image-bytes".length(), store.list("alice").reservedBytes());

        assertThrows(MokuroQuotaExceededException.class, () -> beginUpload("alice"));
        store.cancelUpload("alice", first.id());
        assertEquals(0, store.list("alice").reservedBytes());
    }

    @Test
    void completedVolumeIsPrivateAndDeletionReleasesQuota() throws IOException {
        MokuroVolume volume = uploadVolume("alice");
        assertTrue(store.get("bob", volume.id()).isEmpty());
        assertThrows(MokuroNotFoundException.class, () -> store.openFile("bob", volume.id(), "vol1/image1.jpg"));

        assertTrue(store.delete("alice", volume.id()));
        assertFalse(store.delete("alice", volume.id()));
        assertEquals(0, store.list("alice").usedBytes());
    }

    @Test
    void completionRejectsMissingImageAndCanBeCancelled() {
        var session = store.beginUpload("alice", "vol1.mokuro", List.of(
                new MokuroVolumeStore.FileDescriptor("vol1.mokuro", mokuro.length),
            new MokuroVolumeStore.FileDescriptor("vol1/image1.jpg", "image-bytes".length())
        ));
        store.uploadFile("alice", session.id(), "vol1.mokuro", new ByteArrayInputStream(mokuro));

        assertThrows(IllegalArgumentException.class, () -> store.completeUpload("alice", session.id()));
        store.cancelUpload("alice", session.id());
        assertEquals(0, store.list("alice").reservedBytes());
    }

    @Test
    void uploadRejectsFileSizeMismatch() {
        var session = beginUpload("alice");
        assertThrows(IllegalArgumentException.class, () ->
                store.uploadFile("alice", session.id(), "vol1/image1.jpg", new ByteArrayInputStream(new byte[] {1})));
    }

    private MokuroVolume uploadVolume(String owner) throws IOException {
        var session = beginUpload(owner);
        store.uploadFile(owner, session.id(), "vol1.mokuro", new ByteArrayInputStream(mokuro));
        store.uploadFile(owner, session.id(), "vol1/image1.jpg", new ByteArrayInputStream("image-bytes".getBytes(StandardCharsets.UTF_8)));
        return store.completeUpload(owner, session.id());
    }

    private MokuroVolumeStore.UploadSession beginUpload(String owner) {
        return store.beginUpload(owner, "vol1.mokuro", List.of(
                new MokuroVolumeStore.FileDescriptor("vol1.mokuro", mokuro.length),
                new MokuroVolumeStore.FileDescriptor("vol1/image1.jpg", "image-bytes".length())
        ));
    }
}
