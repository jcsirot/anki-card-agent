package org.chelonix.anki.resource;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;

@QuarkusTest
class NotePayloadResourceTest {

    private static final String FIELDS = "params.note.fields.";

    /**
     * The UI lets the user edit the grammar diagram as raw HTML, so the card posted here is not
     * necessarily the one the server generated. Markup outside the jp-* component system must be
     * dropped rather than forwarded into the Anki note.
     */
    @Test
    @TestSecurity(user = "test@example.com", roles = {"user"})
    void buildNotePayload_dropsUnsafeConstructionHtml() {
        given()
            .contentType("application/json")
            .body("""
                    {
                      "sentence": "猫が好きです。",
                      "translation": "J'aime les chats.",
                      "grammar": {
                        "title": "〜が好きだ",
                        "definition": "Exprime un goût.",
                        "construction": "N + が好きだ",
                        "constructionHtml": "<div class=\\"jp-grammar\\"><img src=x onerror=alert(1)></div>"
                      },
                      "vocabulary": []
                    }
                    """)
        .when()
            .post("/api/anki/note-payload")
        .then()
            .statusCode(200)
            .body(FIELDS + "GrammarConstruction", not(containsString("onerror")))
            .body(FIELDS + "GrammarConstruction", is("N + が好きだ"));
    }

    @Test
    @TestSecurity(user = "test@example.com", roles = {"user"})
    void buildNotePayload_keepsValidDiagram() {
        String diagram = "<div class=\\\"jp-grammar\\\"><span class=\\\"jp-pill\\\">N</span></div>";

        given()
            .contentType("application/json")
            .body("""
                    {
                      "sentence": "猫が好きです。",
                      "translation": "J'aime les chats.",
                      "grammar": {
                        "title": "〜が好きだ",
                        "definition": "Exprime un goût.",
                        "construction": "N + が好きだ",
                        "constructionHtml": "%s"
                      },
                      "vocabulary": []
                    }
                    """.formatted(diagram))
        .when()
            .post("/api/anki/note-payload")
        .then()
            .statusCode(200)
            .body(FIELDS + "GrammarConstruction", containsString("jp-pill"));
    }

    @Test
    @TestSecurity(user = "test@example.com", roles = {"user"})
    void buildNotePayload_escapesTextFields() {
        given()
            .contentType("application/json")
            .body("""
                    {
                      "sentence": "猫が好きです。",
                      "translation": "5 < 10 & <b>gras</b>",
                      "vocabulary": []
                    }
                    """)
        .when()
            .post("/api/anki/note-payload")
        .then()
            .statusCode(200)
            .body(FIELDS + "Translation", not(containsString("<b>")))
            .body(FIELDS + "Translation", containsString("&lt;b&gt;"));
    }

    @Test
    void buildNotePayload_requiresAuthentication() {
        given()
            .contentType("application/json")
            .body("{\"sentence\": \"猫が好きです。\"}")
        .when()
            .post("/api/anki/note-payload")
        .then()
            .statusCode(401);
    }
}
