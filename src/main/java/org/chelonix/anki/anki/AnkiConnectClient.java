package org.chelonix.anki.anki;

import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;

/**
 * Minimal REST client for AnkiConnect (Anki desktop plugin).
 * Requires Anki to be running with the AnkiConnect add-on installed.
 */
@RegisterRestClient(configKey = "anki-connect")
@Path("/")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public interface AnkiConnectClient {

    /** Returns the AnkiConnect API version (should be 6). */
    @POST
    AnkiConnectResponse<Integer> version(AnkiConnectRequest<Void> request);

    /** Adds a note to a deck. Returns the new note ID on success. */
    @POST
    AnkiConnectResponse<Long> addNote(AnkiConnectRequest<AddNoteParams> request);
}
