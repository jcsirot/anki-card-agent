package org.chelonix.anki.resource;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.CoreMatchers.is;

@QuarkusTest
class AuthResourceTest {

    @Test
    @TestSecurity(user = "alice@example.com", roles = {"user"})
    void me_returnsAuthenticatedUserEmail() {
        given()
        .when()
            .get("/api/auth/me")
        .then()
            .statusCode(200)
            .body("email", is("alice@example.com"));
    }

    @Test
    void me_requiresAuthentication() {
        given()
        .when()
            .get("/api/auth/me")
        .then()
            .statusCode(401);
    }
}
