package org.chelonix.anki.resource;

import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import org.chelonix.anki.dictionary.DictionaryEntry;
import org.chelonix.anki.dictionary.JMDictService;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.List;

import static io.restassured.RestAssured.given;
import static org.hamcrest.CoreMatchers.is;

@QuarkusTest
class DictionaryResourceTest {

    @InjectMock
    JMDictService dictService;

    @Test
    @TestSecurity(user = "test@example.com", roles = {"user"})
    void lookup_returnsMainAndAlternateWords() {
        Mockito.when(dictService.lookup("持直す", "もちなおす"))
                .thenReturn(List.of(new DictionaryEntry(
                        "持ち直す",
                        List.of("持直す", "持ちなおす"),
                        List.of("もちなおす"),
                        List.of("to recover")
                )));

        given()
                .queryParam("word", "持直す")
                .queryParam("reading", "もちなおす")
        .when()
                .get("/api/dictionary/lookup")
        .then()
                .statusCode(200)
                .body("[0].word", is("持ち直す"))
                .body("[0].alternateWords.size()", is(2))
                .body("[0].alternateWords[0]", is("持直す"))
                .body("[0].alternateWords[1]", is("持ちなおす"));
    }

    @Test
    void lookup_requiresAuthentication() {
        given()
                .queryParam("word", "持直す")
        .when()
                .get("/api/dictionary/lookup")
        .then()
                .statusCode(401);
    }
}
