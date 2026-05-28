package org.chelonix.anki.userconfig;

/**
 * User-specific configuration persisted server-side.
 * All fields are nullable — null means "use server default".
 */
public record UserConfig(String deckName) {

    /** Returns an empty config (all fields null / default). */
    public static UserConfig empty() {
        return new UserConfig(null);
    }
}
