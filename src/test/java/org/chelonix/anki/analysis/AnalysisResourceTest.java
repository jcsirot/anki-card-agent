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

    @Test
    @TestSecurity(user = "test@example.com", roles = {"user"})
    void testFuriganaAnkiFormat() {
        given()
            .contentType("application/json")
            .body("""
                    {"sentence": "私は学生です。"}
                    """)
        .when()
            .post("/api/analyze/furigana?type=anki")
        .then()
            .statusCode(200)
            .contentType(containsString("text/plain"))
            .body(containsString("私["))
            .body(containsString(" 学生["))
            .body(not(containsString("<ruby>")));
    }

    @Test
    @TestSecurity(user = "test@example.com", roles = {"user"})
    void testFuriganaRubyFormat() {
        given()
            .contentType("application/json")
            .body("""
                    {"sentence": "私は学生です。"}
                    """)
        .when()
            .post("/api/analyze/furigana?type=ruby")
        .then()
            .statusCode(200)
            .contentType(containsString("text/plain"))
            .body(containsString("<ruby>"))
            .body(containsString("<rt>"))
            .body(not(containsString("[")));
    }

    @Test
    @TestSecurity(user = "test@example.com", roles = {"user"})
    void testFuriganaDefaultsToAnkiFormat() {
        given()
            .contentType("application/json")
            .body("""
                    {"sentence": "私は学生です。"}
                    """)
        .when()
            .post("/api/analyze/furigana")
        .then()
            .statusCode(200)
            .body(containsString("["))
            .body(not(containsString("<ruby>")));
    }

    @Test
    @TestSecurity(user = "test@example.com", roles = {"user"})
    void testFuriganaKatakanaNotAnnotated() {
        given()
            .contentType("application/json")
            .body("""
                    {"sentence": "コーヒーを飲む。"}
                    """)
        .when()
            .post("/api/analyze/furigana?type=anki")
        .then()
            .statusCode(200)
            .body(containsString("コーヒー"))
            .body(not(containsString("コーヒー[")));
    }

    @Test
    @TestSecurity(user = "test@example.com", roles = {"user"})
    void testFuriganaHiraganaNotAnnotated() {
        given()
            .contentType("application/json")
            .body("""
                    {"sentence": "あした映画を見る。"}
                    """)
        .when()
            .post("/api/analyze/furigana?type=anki")
        .then()
            .statusCode(200)
            .body(containsString("あした"))
            .body(not(containsString("あした[")));
    }
}
