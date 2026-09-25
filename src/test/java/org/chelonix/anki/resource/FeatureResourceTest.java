package org.chelonix.anki.resource;

import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import org.chelonix.anki.feature.FeatureFlags;
import org.chelonix.anki.userconfig.FileUserConfigStore;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@QuarkusTest
class FeatureResourceTest {

    @InjectMock
    FeatureFlags flags;

    @Test
    @TestSecurity(user = "alice@example.com", roles = {"user"})
    void enabledForAliceUsesOpaqueIdAndReturnsOnlyEnabledFlag() {
        String userId = FileUserConfigStore.userIdFromEmail("alice@example.com");
        when(flags.mangasEnabled(userId)).thenReturn(true);

        Map<?, ?> response = given().when().get("/api/features")
                .then().statusCode(200).extract().as(Map.class);

        assertEquals(Map.of("mangasEnabled", true), response);
        verify(flags).mangasEnabled(userId);
    }

    @Test
    @TestSecurity(user = "bob@example.com", roles = {"user"})
    void disabledForBobUsesDifferentOpaqueId() {
        String userId = FileUserConfigStore.userIdFromEmail("bob@example.com");
        when(flags.mangasEnabled(userId)).thenReturn(false);

        Map<?, ?> response = given().when().get("/api/features")
                .then().statusCode(200).extract().as(Map.class);

        assertEquals(Map.of("mangasEnabled", false), response);
        verify(flags).mangasEnabled(userId);
    }

    @Test
    @TestSecurity(user = "alice@example.com", roles = {"user"})
    void evaluationFailureReturnsServiceUnavailable() {
        String userId = FileUserConfigStore.userIdFromEmail("alice@example.com");
        when(flags.mangasEnabled(userId)).thenThrow(new IllegalStateException("provider error"));

        given().when().get("/api/features")
                .then().statusCode(503);
    }

    @Test
    void requiresAuthentication() {
        given().when().get("/api/features").then().statusCode(401);
    }

    @Test
    @TestSecurity(user = "alice@example.com")
    void requiresUserRole() {
        given().when().get("/api/features").then().statusCode(403);
    }

    @Test
    @TestSecurity(user = "alice@example.com", roles = {"user"})
    void doesNotExposeFeatureWrites() {
        given().contentType("application/json").body("{}")
                .when().post("/api/features").then().statusCode(405);
    }
}
