package org.chelonix.anki.resource;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.is;

@QuarkusTest
class FeatureResourceUnconfiguredTest {

    @Test
    @TestSecurity(user = "alice@example.com", roles = {"user"})
    void unconfiguredFlagsmithDisablesMangas() {
        given().when().get("/api/features")
                .then().statusCode(200).body("mangasEnabled", is(false));
    }
}
