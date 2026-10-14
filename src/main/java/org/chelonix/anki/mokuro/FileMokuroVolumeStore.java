package org.chelonix.anki.mokuro;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.arc.lookup.LookupIfProperty;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

@LookupIfProperty(name = "anki.mokuro.backend", stringValue = "file")
@ApplicationScoped
public class FileMokuroVolumeStore implements MokuroVolumeStore {

    private static final String METADATA_SUFFIX = ".json";
    private static final String PENDING_SUFFIX = ".pending.json";
    private static final long UPLOAD_EXPIRY_SECONDS = 24 * 60 * 60;

    @ConfigProperty(name = "anki.mokuro.dir")
    String storageDirectory;

    @ConfigProperty(name = "anki.mokuro.quota-bytes")
    long quotaBytes;

    @Inject
    ObjectMapper objectMapper;

    @Override
    public synchronized UploadSession beginUpload(String ownerId, String mokuroPath, List<FileDescriptor> files) {
        MokuroVolumeSupport.UploadManifest manifest = MokuroVolumeSupport.validateManifest(mokuroPath, files);
        cleanExpiredUploads(ownerId);
        Library library = list(ownerId);
        long committedAndReserved = library.usedBytes() + library.reservedBytes();
        if (manifest.totalBytes() > quotaBytes - committedAndReserved) {
            throw new MokuroQuotaExceededException(committedAndReserved, manifest.totalBytes(), quotaBytes);
        }

        String uploadId = UUID.randomUUID().toString();
        UploadState upload = new UploadState(
                uploadId,
                manifest.mokuroPath(),
                manifest.files(),
                manifest.totalBytes(),
                Instant.now(),
                Instant.now().plusSeconds(UPLOAD_EXPIRY_SECONDS)
        );
        writeJson(pendingMetadata(ownerId, uploadId), upload);
        return new UploadSession(uploadId, manifest.totalBytes());
    }

    @Override
    public synchronized UploadTarget createUploadTarget(String ownerId, String uploadId, String path) {
        UploadState upload = loadPending(ownerId, uploadId);
        String normalized = MokuroVolumeSupport.normalizeObjectPath(path);
        if (upload.files().stream().noneMatch(file -> file.path().equals(normalized))) {
            throw new IllegalArgumentException("Ce fichier ne fait pas partie du volume.");
        }
        return new UploadTarget(normalized, localUploadUrl(uploadId, normalized));
    }

    @Override
    public synchronized void uploadFile(String ownerId, String uploadId, String path, InputStream content) {
        UploadState upload = loadPending(ownerId, uploadId);
        String normalized = MokuroVolumeSupport.normalizeObjectPath(path);
        FileDescriptor descriptor = upload.files().stream()
                .filter(file -> file.path().equals(normalized))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Ce fichier ne fait pas partie du volume."));
        Path target = pendingFiles(ownerId, uploadId).resolve(normalized).normalize();
        if (!target.startsWith(pendingFiles(ownerId, uploadId))) {
            throw new IllegalArgumentException("Le chemin d’un fichier du volume est invalide.");
        }
        Path temporary = target.resolveSibling(target.getFileName() + "." + UUID.randomUUID() + ".upload");
        try {
            Files.createDirectories(target.getParent());
            long actualSize = Files.copy(content, temporary);
            if (actualSize != descriptor.sizeBytes()) {
                Files.deleteIfExists(temporary);
                throw new IllegalArgumentException("La taille d’un fichier importé ne correspond pas au manifeste.");
            }
            moveReplacing(temporary, target);
        } catch (IOException e) {
            try {
                Files.deleteIfExists(temporary);
            } catch (IOException cleanupError) {
                e.addSuppressed(cleanupError);
            }
            throw new UncheckedIOException("Impossible d’enregistrer le fichier Mokuro importé.", e);
        }
    }

    @Override
    public synchronized MokuroVolume completeUpload(String ownerId, String uploadId) {
        UploadState upload = loadPending(ownerId, uploadId);
        Path pendingDirectory = pendingFiles(ownerId, uploadId);
        List<String> expectedPaths = upload.files().stream().map(FileDescriptor::path).toList();
        for (FileDescriptor file : upload.files()) {
            Path localFile = pendingDirectory.resolve(file.path()).normalize();
            if (!localFile.startsWith(pendingDirectory) || !Files.isRegularFile(localFile)) {
                throw new IllegalArgumentException("Un ou plusieurs fichiers du volume n’ont pas été téléversés.");
            }
            try {
                if (Files.size(localFile) != file.sizeBytes()) {
                    throw new IllegalArgumentException("La taille d’un fichier téléversé est incorrecte.");
                }
            } catch (IOException e) {
                throw new UncheckedIOException("Impossible de vérifier un fichier Mokuro téléversé.", e);
            }
        }

        Path mokuroFile = pendingDirectory.resolve(upload.mokuroPath()).normalize();
        MokuroVolumeSupport.ParsedDocument document;
        byte[] mokuroContent;
        try {
            mokuroContent = Files.readAllBytes(mokuroFile);
            document = MokuroVolumeSupport.parseMokuro(objectMapper, mokuroContent, upload.mokuroPath());
        } catch (IOException e) {
            throw new UncheckedIOException("Impossible de lire le fichier .mokuro téléversé.", e);
        }
        validateImageReferences(upload.mokuroPath(), document, expectedPaths);

        String volumeId = UUID.randomUUID().toString();
        MokuroVolume volume = new MokuroVolume(
                volumeId,
                document.title(),
                document.volume(),
                upload.mokuroPath(),
                document.pageCount(),
                upload.totalBytes(),
                upload.files().size(),
                0,
                document.titleUuid(),
                document.volumeUuid(),
                MokuroVolumeSupport.sha256Hex(mokuroContent),
                Instant.now()
        );
        Path volumeFiles = volumeFiles(ownerId, volumeId);
        Path volumeMetadata = volumeMetadata(ownerId, volumeId);
        try {
            Files.createDirectories(volumeFiles.getParent());
            moveReplacing(pendingDirectory, volumeFiles);
            writeJson(volumeMetadata, volume);
            deleteTree(pendingDirectory(ownerId, uploadId));
            Files.deleteIfExists(pendingMetadata(ownerId, uploadId));
            return volume;
        } catch (IOException e) {
            restoreFinalization(volumeMetadata, volumeFiles, pendingDirectory, e);
            throw new UncheckedIOException("Impossible de finaliser le volume Mokuro.", e);
        } catch (RuntimeException e) {
            restoreFinalization(volumeMetadata, volumeFiles, pendingDirectory, e);
            throw e;
        }
    }

    @Override
    public synchronized void cancelUpload(String ownerId, String uploadId) {
        if (!isUuid(uploadId)) {
            throw new MokuroNotFoundException();
        }
        try {
            Files.deleteIfExists(pendingMetadata(ownerId, uploadId));
            deleteTree(pendingDirectory(ownerId, uploadId));
        } catch (IOException e) {
            throw new UncheckedIOException("Impossible d’annuler l’import Mokuro.", e);
        }
    }

    @Override
    public synchronized Library list(String ownerId) {
        cleanExpiredUploads(ownerId);
        List<MokuroVolume> volumes = new ArrayList<>();
        Path metadataDirectory = volumeMetadataDirectory(ownerId);
        if (Files.exists(metadataDirectory)) {
            try (Stream<Path> files = Files.list(metadataDirectory)) {
                files.filter(Files::isRegularFile)
                        .filter(path -> path.getFileName().toString().endsWith(METADATA_SUFFIX))
                        .map(this::readVolume)
                        .forEach(volumes::add);
            } catch (IOException e) {
                throw new UncheckedIOException("Impossible de lister les volumes Mokuro.", e);
            }
        }
        volumes.sort(Comparator.comparing(MokuroVolume::createdAt).reversed());
        long usedBytes = volumes.stream().mapToLong(MokuroVolume::sizeBytes).sum();
        long reservedBytes = listPending(ownerId).stream().mapToLong(UploadState::totalBytes).sum();
        return new Library(List.copyOf(volumes), usedBytes, reservedBytes, quotaBytes);
    }

    @Override
    public synchronized Optional<MokuroVolume> get(String ownerId, String volumeId) {
        if (!isUuid(volumeId)) {
            return Optional.empty();
        }
        Path metadata = volumeMetadata(ownerId, volumeId);
        if (!Files.isRegularFile(metadata)) {
            return Optional.empty();
        }
        return Optional.of(readVolume(metadata));
    }

    @Override
    public synchronized InputStream openFile(String ownerId, String volumeId, String path) {
        MokuroVolume volume = get(ownerId, volumeId)
                .orElseThrow(MokuroNotFoundException::new);
        String normalized = MokuroVolumeSupport.resolveRequestedPath(path);
        Path volumeDirectory = volumeFiles(ownerId, volume.id());
        Path file = volumeDirectory.resolve(normalized).normalize();
        if (!file.startsWith(volumeDirectory) || !Files.isRegularFile(file)) {
            throw new MokuroNotFoundException();
        }
        try {
            return Files.newInputStream(file);
        } catch (IOException e) {
            throw new UncheckedIOException("Impossible de lire un fichier Mokuro.", e);
        }
    }

    @Override
    public synchronized void updateLastPage(String ownerId, String volumeId, int lastPage) {
        MokuroVolume volume = get(ownerId, volumeId)
                .orElseThrow(MokuroNotFoundException::new);
        int normalizedPage = Math.max(0, Math.min(lastPage, Math.max(0, volume.pageCount() - 1)));
        writeJson(volumeMetadata(ownerId, volumeId), new MokuroVolume(
                volume.id(),
                volume.title(),
                volume.volume(),
                volume.mokuroPath(),
                volume.pageCount(),
                volume.sizeBytes(),
                volume.fileCount(),
                normalizedPage,
                volume.titleUuid(),
                volume.volumeUuid(),
                volume.mokuroSha256(),
                volume.createdAt()
        ));
    }

    @Override
    public synchronized boolean delete(String ownerId, String volumeId) {
        Optional<MokuroVolume> volume = get(ownerId, volumeId);
        if (volume.isEmpty()) return false;
        try {
            deleteTree(volumeFiles(ownerId, volumeId));
            Files.deleteIfExists(volumeMetadata(ownerId, volumeId));
            return true;
        } catch (IOException e) {
            throw new UncheckedIOException("Impossible de supprimer le volume Mokuro.", e);
        }
    }

    private void validateImageReferences(
            String mokuroPath,
            MokuroVolumeSupport.ParsedDocument document,
            List<String> expectedPaths
    ) {
        for (List<String> candidates : document.imageCandidates()) {
            if (candidates.stream().noneMatch(expectedPaths::contains)) {
                throw new IllegalArgumentException("Une image référencée par le fichier .mokuro est absente.");
            }
        }
    }

    private String localUploadUrl(String uploadId, String path) {
        return "/api/mokuro/uploads/" + uploadId + "/file?path="
                + URLEncoder.encode(path, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private List<UploadState> listPending(String ownerId) {
        Path directory = pendingMetadataDirectory(ownerId);
        if (!Files.exists(directory)) return List.of();
        try (Stream<Path> files = Files.list(directory)) {
            return files.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().endsWith(PENDING_SUFFIX))
                    .map(this::readPending)
                    .filter(upload -> upload.expiresAt().isAfter(Instant.now()))
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException("Impossible de vérifier les imports Mokuro en cours.", e);
        }
    }

    private void cleanExpiredUploads(String ownerId) {
        Path directory = pendingMetadataDirectory(ownerId);
        if (!Files.exists(directory)) return;
        for (UploadState upload : listPendingIncludingExpired(ownerId)) {
            if (upload.expiresAt().isBefore(Instant.now())) {
                cancelUpload(ownerId, upload.id());
            }
        }
    }

    private List<UploadState> listPendingIncludingExpired(String ownerId) {
        Path directory = pendingMetadataDirectory(ownerId);
        if (!Files.exists(directory)) return List.of();
        try (Stream<Path> files = Files.list(directory)) {
            return files.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().endsWith(PENDING_SUFFIX))
                    .map(this::readPending)
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException("Impossible de vérifier les imports Mokuro en cours.", e);
        }
    }

    private UploadState loadPending(String ownerId, String uploadId) {
        if (!isUuid(uploadId)) {
            throw new IllegalArgumentException("Import Mokuro introuvable.");
        }
        Path metadata = pendingMetadata(ownerId, uploadId);
        if (!Files.isRegularFile(metadata)) {
            throw new IllegalArgumentException("Import Mokuro introuvable ou expiré.");
        }
        UploadState upload = readPending(metadata);
        if (!upload.expiresAt().isAfter(Instant.now())) {
            cancelUpload(ownerId, uploadId);
            throw new IllegalArgumentException("L’import Mokuro a expiré.");
        }
        return upload;
    }

    private UploadState readPending(Path path) {
        try {
            return objectMapper.readValue(path.toFile(), UploadState.class);
        } catch (IOException e) {
            throw new UncheckedIOException("Impossible de lire un import Mokuro en cours.", e);
        }
    }

    private MokuroVolume readVolume(Path path) {
        try {
            MokuroVolume volume = objectMapper.readValue(path.toFile(), MokuroVolume.class);
            if (volume.mokuroSha256() != null && !volume.mokuroSha256().isBlank()) {
                return volume;
            }
            Path ownerDirectory = path.getParent().getParent();
            Path volumeDirectory = ownerDirectory.resolve("volume-files").resolve(volume.id()).normalize();
            Path mokuroFile = volumeDirectory.resolve(
                    MokuroVolumeSupport.normalizeObjectPath(volume.mokuroPath())
            ).normalize();
            if (!mokuroFile.startsWith(volumeDirectory) || !Files.isRegularFile(mokuroFile)) {
                throw new IOException("Le fichier .mokuro associé au volume est introuvable.");
            }
            MokuroVolume updated = volume.withMokuroSha256(
                    MokuroVolumeSupport.sha256Hex(Files.readAllBytes(mokuroFile))
            );
            writeJson(path, updated);
            return updated;
        } catch (IOException e) {
            throw new UncheckedIOException("Impossible de lire les métadonnées d’un volume Mokuro.", e);
        }
    }

    private void writeJson(Path path, Object value) {
        Path temporary = path.resolveSibling(path.getFileName() + "." + UUID.randomUUID() + ".tmp");
        try {
            Files.createDirectories(path.getParent());
            objectMapper.writerWithDefaultPrettyPrinter().writeValue(temporary.toFile(), value);
            moveReplacing(temporary, path);
        } catch (IOException e) {
            try {
                Files.deleteIfExists(temporary);
            } catch (IOException cleanupError) {
                e.addSuppressed(cleanupError);
            }
            throw new UncheckedIOException("Impossible d’enregistrer les métadonnées d’un volume Mokuro.", e);
        }
    }

    private void restoreFinalization(Path metadata, Path volumeFiles, Path pendingFiles, Exception failure) {
        try {
            Files.deleteIfExists(metadata);
        } catch (IOException cleanupError) {
            failure.addSuppressed(cleanupError);
        }
        if (Files.exists(volumeFiles)) {
            try {
                moveReplacing(volumeFiles, pendingFiles);
            } catch (IOException restoreError) {
                failure.addSuppressed(restoreError);
            }
        }
    }

    private void moveReplacing(Path source, Path target) throws IOException {
        Files.createDirectories(target.getParent());
        try {
            Files.move(source, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private void deleteTree(Path path) throws IOException {
        if (!Files.exists(path)) return;
        try (Stream<Path> paths = Files.walk(path)) {
            for (Path item : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(item);
            }
        }
    }

    private boolean isUuid(String value) {
        try {
            UUID.fromString(value);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    private Path ownerDirectory(String ownerId) {
        return Path.of(storageDirectory).resolve(ownerId).normalize();
    }

    private Path pendingMetadataDirectory(String ownerId) {
        return ownerDirectory(ownerId).resolve("pending-metadata");
    }

    private Path pendingDirectory(String ownerId, String uploadId) {
        return ownerDirectory(ownerId).resolve("pending-files").resolve(uploadId);
    }

    private Path pendingMetadata(String ownerId, String uploadId) {
        return pendingMetadataDirectory(ownerId).resolve(uploadId + PENDING_SUFFIX);
    }

    private Path pendingFiles(String ownerId, String uploadId) {
        return pendingDirectory(ownerId, uploadId).resolve("files");
    }

    private Path volumeMetadataDirectory(String ownerId) {
        return ownerDirectory(ownerId).resolve("volume-metadata");
    }

    private Path volumeFilesDirectory(String ownerId) {
        return ownerDirectory(ownerId).resolve("volume-files");
    }

    private Path volumeFiles(String ownerId, String volumeId) {
        return volumeFilesDirectory(ownerId).resolve(volumeId);
    }

    private Path volumeMetadata(String ownerId, String volumeId) {
        return volumeMetadataDirectory(ownerId).resolve(volumeId + METADATA_SUFFIX);
    }

    private record UploadState(
            String id,
            String mokuroPath,
            List<FileDescriptor> files,
            long totalBytes,
            Instant createdAt,
            Instant expiresAt
    ) {}
}
