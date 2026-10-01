package org.chelonix.anki.resource;

import io.quarkus.security.identity.SecurityIdentity;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.CoreMatchers.is;
import static org.hamcrest.CoreMatchers.nullValue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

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
            .body("email", is("alice@example.com"))
            .body("picture", nullValue());
    }

    @Test
    void me_requiresAuthentication() {
        given()
        .when()
            .get("/api/auth/me")
        .then()
            .statusCode(401);
    }

    @Test
    void me_returnsPictureClaimWhenAvailable() {
        JsonWebToken token = mock(JsonWebToken.class);
        when(token.getName()).thenReturn("alice@example.com");
        when(token.getClaim("picture")).thenReturn("https://example.com/avatar.png");
        SecurityIdentity identity = mock(SecurityIdentity.class);
        when(identity.getPrincipal()).thenReturn(token);
        AuthResource resource = new AuthResource();
        resource.identity = identity;

        AuthResource.UserInfo userInfo = resource.me();

        org.junit.jupiter.api.Assertions.assertEquals("https://example.com/avatar.png", userInfo.picture());
    }
}
