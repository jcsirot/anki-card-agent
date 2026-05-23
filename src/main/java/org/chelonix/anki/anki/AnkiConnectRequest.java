package org.chelonix.anki.anki;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Generic AnkiConnect request envelope.
 * See https://foosoft.net/projects/anki-connect/
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record AnkiConnectRequest<P>(
        int version,
        String action,
        P params
) {
    public AnkiConnectRequest(String action, P params) {
        this(6, action, params);
    }
}
