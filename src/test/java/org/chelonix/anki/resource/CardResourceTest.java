package org.chelonix.anki.resource;

import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import org.chelonix.anki.agent.GrammarAiService;
import org.chelonix.anki.agent.GrammarDiagramAiService;
import org.chelonix.anki.agent.TranslationAiService;
import org.chelonix.anki.agent.VocabularyAiService;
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
import static org.hamcrest.CoreMatchers.nullValue;

@QuarkusTest
class CardResourceTest {

    @InjectMock TranslationAiService  translationService;
    @InjectMock VocabularyAiService   vocabularyService;
    @InjectMock GrammarAiService      grammarService;
    @InjectMock GrammarDiagramAiService grammarDiagramService;

    private static final List<VocabularyItem> VOCAB = List.of(
            new VocabularyItem("週末", "週末", "しゅうまつ", PartOfSpeech.NOUN, "week-end"),
            new VocabularyItem("映画", "映画", "えいが",   PartOfSpeech.NOUN, "film"),
            new VocabularyItem("見る", "見る", "みる",    PartOfSpeech.VERB_TRANSITIVE, "regarder")
    );

    @BeforeEach
    void setUp() {
        Mockito.when(translationService.translate(Mockito.any()))
               .thenReturn("Il m'arrive de regarder des films le week-end.");

        Mockito.when(vocabularyService.generateVocabulary(Mockito.any(), Mockito.any()))
               .thenReturn(new VocabularyAiService.VocabularyResponse(VOCAB));

        Mockito.when(grammarService.generateGrammar(Mockito.any(), Mockito.any()))
               .thenReturn(new GrammarSection(
                       "〜ことがある",
                       "Utilisez 〜ことがある pour exprimer que quelque chose se produit parfois.",
                       "V-る + ことがある"
               ));

        Mockito.when(grammarDiagramService.generateDiagram(Mockito.any(), Mockito.any()))
               .thenReturn("<div class=\"jp-grammar\"><span class=\"jp-pill\">V-る</span></div>");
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
            .body("sentence",              is("週末に映画を見ることがある。"))
            .body("translation",           is("Il m'arrive de regarder des films le week-end."))
            .body("imagePrompt",           nullValue())
            .body("grammar.title",         is("〜ことがある"))
            .body("grammar.constructionHtml", notNullValue())
            .body("vocabulary.size()",     is(3));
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
