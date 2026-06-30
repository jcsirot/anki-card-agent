package org.chelonix.anki.resource;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;
import org.chelonix.anki.library.LibraryTextStore;
import org.chelonix.anki.library.NewLibraryText;
import org.chelonix.anki.userconfig.FileUserConfigStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;

@QuarkusTest
class LibraryResourceTest {

    @Inject
    Instance<LibraryTextStore> store;

    @BeforeEach
    void clearStorage() throws IOException {
        Path root = Path.of("target/test-library-texts");
        if (!Files.exists(root)) {
            return;
        }
        try (var stream = Files.walk(root)) {
            stream.sorted(Comparator.reverseOrder())
                    .forEach(path -> {
                        try {
                            Files.delete(path);
                        } catch (IOException e) {
                            throw new RuntimeException(e);
                        }
                    });
        }
    }

    @Test
    @TestSecurity(user = "alice@example.com", roles = {"user"})
    void listTexts_returnsOnlyCurrentUserTexts() {
        String alice = FileUserConfigStore.userIdFromEmail("alice@example.com");
        String bob = FileUserConfigStore.userIdFromEmail("bob@example.com");

        store.get().create(alice, new NewLibraryText("Alice 1", List.of("a"), "content-a", "text/plain"));
        store.get().create(alice, new NewLibraryText("Alice 2", List.of("b"), "content-b", "text/plain"));
        store.get().create(bob, new NewLibraryText("Bob 1", List.of("x"), "content-x", "text/plain"));

        given()
        .when()
            .get("/api/library/texts")
        .then()
            .statusCode(200)
            .body("$", hasSize(2))
            .body("[0].title", is("Alice 2"))
            .body("[1].title", is("Alice 1"));
    }

    @Test
    void listTexts_requiresAuthentication() {
        given()
        .when()
            .get("/api/library/texts")
        .then()
            .statusCode(401);
    }
}
