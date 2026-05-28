package org.chelonix.anki.analysis;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;

@QuarkusTest
class AnalysisResourceTest {

    @Test
    @TestSecurity(user = "test@example.com", roles = {"user"})
    void testAnalyzeSentence() {
        given()
            .contentType("application/json")
            .body("""
                    {"sentence": "週末に映画を見ることがある。"}
                    """)
        .when()
            .post("/api/analyze")
        .then()
            .statusCode(200)
            .body("$", not(empty()))
            .body("[0].surface", notNullValue())
            .body("[0].partOfSpeech", notNullValue());
    }
}
