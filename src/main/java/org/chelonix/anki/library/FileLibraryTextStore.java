package org.chelonix.anki.library;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.arc.lookup.LookupIfProperty;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

@LookupIfProperty(name = "anki.library.backend", stringValue = "file")
@ApplicationScoped
public class FileLibraryTextStore implements LibraryTextStore {

    @ConfigProperty(name = "anki.library.dir")
    String libraryDir;

    @Inject
    ObjectMapper objectMapper;

    @Override
    public LibraryText create(String ownerId, NewLibraryText text) {
        LibraryText libraryText = new LibraryText(
                UUID.randomUUID().toString(),
                text.title(),
                text.tags() == null ? List.of() : List.copyOf(text.tags()),
                text.content(),
                text.contentType(),
                Instant.now()
        );
        Path file = resolveFile(ownerId, libraryText.id());
        try {
            Files.createDirectories(file.getParent());
            objectMapper.writerWithDefaultPrettyPrinter().writeValue(file.toFile(), libraryText);
            return libraryText;
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to write library text: " + file, e);
        }
    }

    @Override
    public List<LibraryText> listByOwner(String ownerId) {
        Path ownerDir = resolveOwnerDir(ownerId);
        if (!Files.exists(ownerDir)) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(ownerDir)) {
            return files
                    .filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().endsWith(".json"))
                    .map(this::readLibraryText)
                    .sorted(Comparator.comparing(LibraryText::createdAt).reversed())
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to list library texts for owner: " + ownerId, e);
        }
    }

    @Override
    public long countByOwner(String ownerId) {
        return listByOwner(ownerId).size();
    }

    @Override
    public Optional<LibraryText> getByOwnerAndId(String ownerId, String textId) {
        Path file = resolveFile(ownerId, textId);
        if (!Files.exists(file)) {
            return Optional.empty();
        }
        return Optional.of(readLibraryText(file));
    }

    @Override
    public boolean deleteByOwnerAndId(String ownerId, String textId) {
        Path file = resolveFile(ownerId, textId);
        try {
            return Files.deleteIfExists(file);
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to delete library text: " + file, e);
        }
    }

    private LibraryText readLibraryText(Path path) {
        try {
            return objectMapper.readValue(path.toFile(), LibraryText.class);
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to read library text: " + path, e);
        }
    }

    private Path resolveOwnerDir(String ownerId) {
        return Path.of(libraryDir).resolve(ownerId);
    }

    private Path resolveFile(String ownerId, String textId) {
        return resolveOwnerDir(ownerId).resolve(textId + ".json");
    }
}
