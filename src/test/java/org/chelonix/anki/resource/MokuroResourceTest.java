package org.chelonix.anki.resource;

import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import org.chelonix.anki.feature.FeatureFlags;
import org.chelonix.anki.userconfig.FileUserConfigStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@QuarkusTest
class MokuroResourceTest {

    private static final String MOKURO = """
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
            """;
    private static final byte[] IMAGE = new byte[] {1, 2, 3, 4};

    @InjectMock
    FeatureFlags flags;

    @BeforeEach
    void clearStorage() throws IOException {
        Path root = Path.of("target/test-mokuro-volumes");
        if (Files.exists(root)) {
            try (var paths = Files.walk(root)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                    Files.deleteIfExists(path);
                }
            }
        }
        when(flags.mangasEnabled(anyString())).thenReturn(true);
    }

    @Test
    @TestSecurity(user = "alice@example.com", roles = {"user"})
    void uploadsListsReadsAndDeletesMokuroVolumePreservingImageDirectory() {
        String uploadId = beginUpload();
        upload(uploadId, "vol1.mokuro", MOKURO.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        upload(uploadId, "vol1/image1.jpg", IMAGE);

        String volumeId = given()
                .when()
                    .post("/api/mokuro/uploads/" + uploadId + "/complete")
                .then()
                    .statusCode(200)
                    .body("volume", is("vol1"))
                    .body("mokuroPath", is("vol1.mokuro"))
                    .extract().path("id");

        given()
        .when()
            .get("/api/mokuro/volumes")
        .then()
            .statusCode(200)
            .body("volumes.size()", is(1))
            .body("volumes[0].mokuroSha256", notNullValue())
            .body("usedBytes", is(MOKURO.getBytes(java.nio.charset.StandardCharsets.UTF_8).length + IMAGE.length));

        byte[] image = given()
            .queryParam("path", "vol1/image1.jpg")
        .when()
            .get("/api/mokuro/volumes/" + volumeId + "/file")
        .then()
            .statusCode(200)
            .extract().asByteArray();
        assertEquals(IMAGE.length, image.length);

        given()
        .when()
            .delete("/api/mokuro/volumes/" + volumeId)
        .then()
            .statusCode(204);
        given()
        .when()
            .get("/api/mokuro/volumes")
        .then()
            .statusCode(200)
            .body("volumes.size()", is(0))
            .body("usedBytes", is(0));
    }

    @Test
    @TestSecurity(user = "alice@example.com", roles = {"user"})
    void rejectsVolumeWhenQuotaWouldBeExceeded() {
        given()
            .contentType("application/json")
            .body("""
                    {
                      "mokuroPath": "vol1.mokuro",
                      "files": [
                        {"path": "vol1.mokuro", "sizeBytes": 1},
                        {"path": "vol1/image1.jpg", "sizeBytes": 5368709120}
                      ]
                    }
                    """)
        .when()
            .post("/api/mokuro/uploads")
        .then()
            .statusCode(409)
            .body("error", is("Le volume dépasse l’espace disponible dans votre quota."));
    }

    @Test
    @TestSecurity(user = "alice@example.com", roles = {"user"})
    void doesNotExposeMokuroApiWhenFeatureIsDisabled() {
        when(flags.mangasEnabled(FileUserConfigStore.userIdFromEmail("alice@example.com"))).thenReturn(false);

        given()
        .when()
            .get("/api/mokuro/volumes")
        .then()
            .statusCode(404);
    }

    @Test
    void requiresAuthentication() {
        given()
        .when()
            .get("/api/mokuro/volumes")
        .then()
            .statusCode(401);
    }

    private String beginUpload() {
        return given()
                .contentType("application/json")
                .body("""
                        {
                          "mokuroPath": "vol1.mokuro",
                          "files": [
                            {"path": "vol1.mokuro", "sizeBytes": %d},
                            {"path": "vol1/image1.jpg", "sizeBytes": %d}
                          ]
                        }
                        """.formatted(
                        MOKURO.getBytes(java.nio.charset.StandardCharsets.UTF_8).length,
                        IMAGE.length
                ))
        .when()
            .post("/api/mokuro/uploads")
        .then()
            .statusCode(200)
            .extract().path("id");
    }

    private void upload(String uploadId, String path, byte[] content) {
        String target = given()
                .queryParam("path", path)
        .when()
            .post("/api/mokuro/uploads/" + uploadId + "/target")
        .then()
            .statusCode(200)
            .extract().path("url");

        given()
            .urlEncodingEnabled(false)
            .contentType("application/octet-stream")
            .body(content)
        .when()
            .put(target)
        .then()
            .statusCode(204);
    }
}
