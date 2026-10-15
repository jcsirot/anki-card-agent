package org.chelonix.anki.mokuro;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MokuroVolumeSupportTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void imageCandidatesResolveImagesInsideVolumeDirectory() {
        var candidates = MokuroVolumeSupport.imagePathCandidates(
                "vol1.mokuro",
                "vol1",
                "image1.jpg"
        );

        assertTrue(candidates.contains("vol1/image1.jpg"));
    }

    @Test
    void parseMokuroReadsVolumeAndPageImageReferences() {
        var parsed = MokuroVolumeSupport.parseMokuro(
                objectMapper,
                mokuroJson().getBytes(java.nio.charset.StandardCharsets.UTF_8),
                "vol1.mokuro"
        );

        assertEquals("Volume 1", parsed.title());
        assertEquals("vol1", parsed.volume());
        assertEquals(1, parsed.pageCount());
        assertTrue(parsed.imageCandidates().getFirst().contains("vol1/image1.jpg"));
    }

    @Test
    void validateManifestKeepsOriginalVolumeImagePaths() {
        var manifest = MokuroVolumeSupport.validateManifest(
                "vol1.mokuro",
                List.of(
                        new MokuroVolumeStore.FileDescriptor("vol1.mokuro", 20),
                        new MokuroVolumeStore.FileDescriptor("vol1/image1.jpg", 128)
                )
        );

        assertEquals("vol1.mokuro", manifest.mokuroPath());
        assertEquals("vol1/image1.jpg", manifest.files().get(1).path());
        assertEquals(148, manifest.totalBytes());
    }

    @Test
    void validateManifestRejectsParentTraversalAndDuplicatePaths() {
        assertThrows(IllegalArgumentException.class, () ->
                MokuroVolumeSupport.validateManifest(
                        "vol1.mokuro",
                        List.of(
                                new MokuroVolumeStore.FileDescriptor("vol1.mokuro", 20),
                                new MokuroVolumeStore.FileDescriptor("../secret.jpg", 10)
                        )
                ));
        assertThrows(IllegalArgumentException.class, () ->
                MokuroVolumeSupport.validateManifest(
                        "vol1.mokuro",
                        List.of(
                                new MokuroVolumeStore.FileDescriptor("vol1.mokuro", 20),
                                new MokuroVolumeStore.FileDescriptor("vol1.mokuro", 20)
                        )
                ));
    }

    @Test
    void parseMokuroRejectsEmptyPagesAndUnsafeImageReferences() {
        assertThrows(IllegalArgumentException.class, () ->
                MokuroVolumeSupport.parseMokuro(objectMapper,
                        "{\"pages\":[]}".getBytes(java.nio.charset.StandardCharsets.UTF_8),
                        "vol1.mokuro"));
        var parsed = MokuroVolumeSupport.parseMokuro(
                objectMapper,
                mokuroJson("../secret.jpg").getBytes(java.nio.charset.StandardCharsets.UTF_8),
                "vol1.mokuro"
        );
        assertFalse(parsed.imageCandidates().getFirst().contains("../secret.jpg"));
    }

    private String mokuroJson() {
        return mokuroJson("image1.jpg");
    }

    private String mokuroJson(String imagePath) {
        return """
                {
                  "title": "Volume 1",
                  "volume": "vol1",
                  "pages": [
                    {
                      "img_path": "%s",
                      "img_width": 800,
                      "img_height": 1200,
                      "blocks": []
                    }
                  ]
                }
                """.formatted(imagePath);
    }
}
