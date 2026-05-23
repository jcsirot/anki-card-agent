package org.chelonix.anki.anki;

/**
 * Generic AnkiConnect response envelope.
 * {@code error} is null on success; {@code result} is null on error.
 */
public record AnkiConnectResponse<R>(
        R result,
        String error
) {
    public boolean isSuccess() {
        return error == null;
    }
}
