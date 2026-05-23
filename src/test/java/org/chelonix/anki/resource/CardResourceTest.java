package org.chelonix.anki.resource;

import io.quarkus.test.junit.QuarkusTest;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.CoreMatchers.notNullValue;

@QuarkusTest
class CardResourceTest {

    @Test
    void testGenerateEndpointIsReachable() {
        given()
            .contentType("application/json")
            .body("""
                    {
                      "sentence": "週末に映画を見ることがある。",
                      "grammarPoint": "〜ことがある",
                      "vocabularyWords": ["週末", "映画", "見る"]
                    }
                    """)
        .when()
            .post("/api/cards")
        .then()
            .statusCode(200)
            .body("sentence", notNullValue())
            .body("translation", notNullValue())
            .body("imagePrompt", notNullValue())
            .body("vocabulary", notNullValue());
    }
}
