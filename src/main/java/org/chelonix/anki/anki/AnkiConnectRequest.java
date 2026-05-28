package org.chelonix.anki.anki;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Generic AnkiConnect Plus request envelope.
 * See https://github.com/Soki-Team/Anki-Connect-Plus/blob/main/SUPPORTED_ACTIONS.md#model-actions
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
