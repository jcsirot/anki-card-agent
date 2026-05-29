package org.chelonix.anki.userconfig;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.arc.lookup.LookupIfProperty;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/**
 * {@link UserConfigStore} implementation that stores each user's config as a
 * JSON file under {@code anki.user-config.dir}.
 *
 * <p>The file is named after a UUID v3 derived from the user's email address,
 * which is deterministic and avoids leaking the raw email in the file system.
 */
@LookupIfProperty(name = "anki.user-config.backend", stringValue = "file")
@ApplicationScoped
public class FileUserConfigStore implements UserConfigStore {

    @ConfigProperty(name = "anki.user-config.dir")
    String configDir;

    @Inject
    ObjectMapper objectMapper;

    /** Derive a stable, opaque UUID from a user email. */
    public static String userIdFromEmail(String email) {
        return UUID.nameUUIDFromBytes(email.toLowerCase(java.util.Locale.ROOT)
                .getBytes(StandardCharsets.UTF_8))
                .toString();
    }

    @Override
    public UserConfig load(String userId) {
        Path file = resolveFile(userId);
        if (!Files.exists(file)) {
            return UserConfig.empty();
        }
        try {
            return objectMapper.readValue(file.toFile(), UserConfig.class);
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to read user config: " + file, e);
        }
    }

    @Override
    public void save(String userId, UserConfig config) {
        Path file = resolveFile(userId);
        try {
            Files.createDirectories(file.getParent());
            objectMapper.writerWithDefaultPrettyPrinter().writeValue(file.toFile(), config);
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to write user config: " + file, e);
        }
    }

    private Path resolveFile(String userId) {
        return Path.of(configDir).resolve(userId + ".json");
    }
}
