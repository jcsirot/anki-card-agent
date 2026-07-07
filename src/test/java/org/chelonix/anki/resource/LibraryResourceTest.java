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
    @TestSecurity(user = "alice@example.com", roles = {"user"})
    void createText_importsTxtAndListsIt() {
        given()
            .contentType("application/json")
            .body("""
                    {
                      "title": "Mon texte",
                      "tags": ["roman", " jp ", "roman", ""],
                      "content": "これはテストです。",
                      "contentType": "text/plain"
                    }
                    """)
        .when()
            .post("/api/library/texts")
        .then()
            .statusCode(200)
            .body("title", is("Mon texte"))
            .body("tags[0]", is("roman"))
            .body("tags[1]", is("jp"));

        given()
        .when()
            .get("/api/library/texts")
        .then()
            .statusCode(200)
            .body("$", hasSize(1))
            .body("[0].title", is("Mon texte"));
    }

    @Test
    @TestSecurity(user = "alice@example.com", roles = {"user"})
    void createText_rejectsEmptyContent() {
        given()
            .contentType("application/json")
            .body("""
                    {
                      "title": "Vide",
                      "tags": [],
                      "content": "   ",
                      "contentType": "text/plain"
                    }
                    """)
        .when()
            .post("/api/library/texts")
        .then()
            .statusCode(400)
            .body("error", is("Le contenu est obligatoire."));
    }

    @Test
    @TestSecurity(user = "alice@example.com", roles = {"user"})
    void createText_rejectsNonPlainTextType() {
        given()
            .contentType("application/json")
            .body("""
                    {
                      "title": "Markdown",
                      "tags": [],
                      "content": "## test",
                      "contentType": "text/markdown"
                    }
                    """)
        .when()
            .post("/api/library/texts")
        .then()
            .statusCode(400)
            .body("error", is("Le type de contenu doit être text/plain."));
    }

    @Test
    @TestSecurity(user = "alice@example.com", roles = {"user"})
    void createText_rejectsOverOneMegabyte() {
        String huge = "a".repeat(1_048_577);

        given()
            .contentType("application/json")
            .body("""
                    {
                      "title": "Gros",
                      "tags": [],
                      "content": "%s",
                      "contentType": "text/plain"
                    }
                    """.formatted(huge))
        .when()
            .post("/api/library/texts")
        .then()
            .statusCode(413)
            .body("error", is("Le texte dépasse la taille maximale de 1 Mo."));
    }

    @Test
    @TestSecurity(user = "alice@example.com", roles = {"user"})
    void createText_rejectsWhenUserReachedLimit() {
        String alice = FileUserConfigStore.userIdFromEmail("alice@example.com");
        for (int i = 0; i < 50; i++) {
            store.get().create(alice, new NewLibraryText("Doc " + i, List.of(), "content", "text/plain"));
        }

        given()
            .contentType("application/json")
            .body("""
                    {
                      "title": "Overflow",
                      "tags": [],
                      "content": "encore un texte",
                      "contentType": "text/plain"
                    }
                    """)
        .when()
            .post("/api/library/texts")
        .then()
            .statusCode(409)
            .body("error", is("La bibliothèque est limitée à 50 textes."));
    }

    @Test
    @TestSecurity(user = "alice@example.com", roles = {"user"})
    void getText_returnsDetailsForCurrentUser() {
        String alice = FileUserConfigStore.userIdFromEmail("alice@example.com");
        var created = store.get().create(alice, new NewLibraryText("Alice detail", List.of("t1"), "contenu", "text/plain"));

        given()
        .when()
            .get("/api/library/texts/" + created.id())
        .then()
            .statusCode(200)
            .body("id", is(created.id()))
            .body("title", is("Alice detail"))
            .body("content", is("contenu"));
    }

    @Test
    @TestSecurity(user = "alice@example.com", roles = {"user"})
    void getText_returnsNotFoundForAnotherUsersText() {
        String bob = FileUserConfigStore.userIdFromEmail("bob@example.com");
        var bobText = store.get().create(bob, new NewLibraryText("Bob secret", List.of("x"), "private", "text/plain"));

        given()
        .when()
            .get("/api/library/texts/" + bobText.id())
        .then()
            .statusCode(404)
            .body("error", is("Texte introuvable."));
    }

    @Test
    @TestSecurity(user = "alice@example.com", roles = {"user"})
    void getText_returnsNotFoundWhenMissing() {
        given()
        .when()
            .get("/api/library/texts/does-not-exist")
        .then()
            .statusCode(404)
            .body("error", is("Texte introuvable."));
    }

    @Test
    @TestSecurity(user = "alice@example.com", roles = {"user"})
    void deleteText_removesOwnedText() {
        String alice = FileUserConfigStore.userIdFromEmail("alice@example.com");
        var created = store.get().create(alice, new NewLibraryText("À supprimer", List.of("x"), "contenu", "text/plain"));

        given()
        .when()
            .delete("/api/library/texts/" + created.id())
        .then()
            .statusCode(204);

        given()
        .when()
            .get("/api/library/texts")
        .then()
            .statusCode(200)
            .body("$", hasSize(0));
    }

    @Test
    @TestSecurity(user = "alice@example.com", roles = {"user"})
    void deleteText_returnsNotFoundWhenMissing() {
        given()
        .when()
            .delete("/api/library/texts/does-not-exist")
        .then()
            .statusCode(404)
            .body("error", is("Texte introuvable."));
    }

    @Test
    @TestSecurity(user = "alice@example.com", roles = {"user"})
    void deleteText_returnsNotFoundForAnotherUsersText() {
        String bob = FileUserConfigStore.userIdFromEmail("bob@example.com");
        var bobText = store.get().create(bob, new NewLibraryText("Bob secret", List.of("x"), "private", "text/plain"));

        given()
        .when()
            .delete("/api/library/texts/" + bobText.id())
        .then()
            .statusCode(404)
            .body("error", is("Texte introuvable."));
    }

    @Test
    void listTexts_requiresAuthentication() {
        given()
        .when()
            .get("/api/library/texts")
        .then()
            .statusCode(401);
    }

    @Test
    void createText_requiresAuthentication() {
        given()
            .contentType("application/json")
            .body("""
                    {
                      "title": "Sans auth",
                      "tags": [],
                      "content": "test",
                      "contentType": "text/plain"
                    }
                    """)
        .when()
            .post("/api/library/texts")
        .then()
            .statusCode(401);
    }

    @Test
    void getText_requiresAuthentication() {
        given()
        .when()
            .get("/api/library/texts/any-id")
        .then()
            .statusCode(401);
    }

    @Test
    void deleteText_requiresAuthentication() {
        given()
        .when()
            .delete("/api/library/texts/any-id")
        .then()
            .statusCode(401);
    }
}
