package org.chelonix.anki.userconfig;

/**
 * Persistence interface for user-specific configuration.
 *
 * <p>Implementations identify users by an opaque {@code userId} string (typically
 * a UUID derived from the user's email). A user with no stored config receives
 * {@link UserConfig#empty()} from {@link #load}.
 *
 * <p>To add a new backend (database, remote key-value store, …):
 * <ol>
 *   <li>Create a class that implements this interface and annotate it {@code @ApplicationScoped}.
 *   <li>If multiple implementations coexist, add a CDI qualifier to select the active one
 *       and inject it via that qualifier in {@code UserConfigResource}.
 * </ol>
 */
public interface UserConfigStore {

    /**
     * Load the configuration for the given user.
     * Returns {@link UserConfig#empty()} if no configuration has been saved yet.
     *
     * @param userId opaque user identifier
     * @return the stored config, never null
     */
    UserConfig load(String userId);

    /**
     * Persist the configuration for the given user, replacing any existing entry.
     *
     * @param userId opaque user identifier
     * @param config the config to save
     */
    void save(String userId, UserConfig config);
}
