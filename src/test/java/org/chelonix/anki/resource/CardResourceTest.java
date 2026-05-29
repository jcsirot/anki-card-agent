package org.chelonix.anki.resource;

import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import org.chelonix.anki.agent.AnkiCardAiService;
import org.chelonix.anki.card.AnkiCard;
import org.chelonix.anki.card.GrammarSection;
import org.chelonix.anki.card.PartOfSpeech;
import org.chelonix.anki.card.VocabularyItem;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.List;

import static io.restassured.RestAssured.given;
import static org.hamcrest.CoreMatchers.is;
import static org.hamcrest.CoreMatchers.notNullValue;

@QuarkusTest
class CardResourceTest {

    @InjectMock
    AnkiCardAiService aiService;

    @BeforeEach
    void setUp() {
        AnkiCard stubbedCard = new AnkiCard(
                "週末に映画を見ることがある。",
                "Il m'arrive de regarder des films le week-end.",
                "A person relaxing at home watching a movie on a weekend afternoon.",
                new GrammarSection(
                        "〜ことがある",
                        "Utilisez 〜ことがある pour exprimer que quelque chose se produit parfois.",
                        "V-る + ことがある"
                ),
                List.of(
                        new VocabularyItem("週末", "週末", "しゅうまつ", PartOfSpeech.NOUN, "week-end"),
                        new VocabularyItem("映画", "映画", "えいが", PartOfSpeech.NOUN, "film"),
                        new VocabularyItem("見る", "見る", "みる", PartOfSpeech.VERB_TRANSITIVE, "regarder")
                )
        );
        Mockito.when(aiService.generateCard(Mockito.any(), Mockito.any(), Mockito.any()))
               .thenReturn(stubbedCard);
    }

    @Test
    @TestSecurity(user = "test@example.com", roles = {"user"})
    void testGenerateReturnsCard() {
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
            .body("sentence",     is("週末に映画を見ることがある。"))
            .body("translation",  notNullValue())
            .body("imagePrompt",  notNullValue())
            .body("grammar.title", is("〜ことがある"))
            .body("vocabulary.size()", is(3));
    }

    @Test
    void testGenerateRequiresAuthentication() {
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
            .statusCode(401);
    }
}
