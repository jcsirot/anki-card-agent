package org.chelonix.anki.anki;

import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.Socket;

import static org.junit.jupiter.api.Assertions.*;

@QuarkusTest
class AnkiConnectClientTest {

    @Inject
    @RestClient
    AnkiConnectClient ankiConnectClient;

    @Test
    void testAnkiConnectVersion() {
        assumeAnkiIsRunning();

        AnkiConnectResponse<Integer> response = ankiConnectClient.version(
                new AnkiConnectRequest<>("version", null)
        );

        assertNotNull(response);
        assertNull(response.error(), "AnkiConnect returned an error: " + response.error());
        assertNotNull(response.result());
        assertTrue(response.result() >= 6, "Expected AnkiConnect API version >= 6, got: " + response.result());
    }

    /** Skips the test gracefully if Anki is not running on localhost:8765. */
    private static void assumeAnkiIsRunning() {
        boolean ankiReachable = false;
        try (Socket socket = new Socket("localhost", 8765)) {
            ankiReachable = true;
        } catch (IOException ignored) {
        }
        Assumptions.assumeTrue(ankiReachable, "Anki is not running on localhost:8765 — skipping test");
    }
}
