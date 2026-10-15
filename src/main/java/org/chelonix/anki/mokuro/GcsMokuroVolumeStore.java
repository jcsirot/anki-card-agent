package org.chelonix.anki.mokuro;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.auth.oauth2.GoogleCredentials;
import com.google.cloud.Timestamp;
import com.google.cloud.firestore.CollectionReference;
import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.QueryDocumentSnapshot;
import com.google.cloud.firestore.QuerySnapshot;
import com.google.cloud.firestore.Transaction;
import com.google.cloud.storage.Blob;
import com.google.cloud.storage.Storage;
import com.google.cloud.storage.StorageOptions;
import com.google.api.gax.paging.Page;
import io.quarkus.arc.lookup.LookupIfProperty;
import io.quarkus.arc.profile.IfBuildProfile;
import io.quarkus.scheduler.Scheduled;
import jakarta.annotation.PostConstruct;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.channels.Channels;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

@IfBuildProfile("prod")
@LookupIfProperty(name = "anki.mokuro.backend", stringValue = "gcs")
@ApplicationScoped
public class GcsMokuroVolumeStore implements MokuroVolumeStore {

    private static final Logger LOG = Logger.getLogger(GcsMokuroVolumeStore.class);
    private static final String ROOT_COLLECTION = "mokuroUsers";
    private static final String VOLUMES_COLLECTION = "volumes";
    private static final String UPLOADS_COLLECTION = "uploads";
    private static final String TARGETS_COLLECTION = "targets";
    private static final String DELETION_STATUS_FIELD = "deletionStatus";
    private static final String DELETING_STATUS = "deleting";
    private static final String STORAGE_SCOPE = "https://www.googleapis.com/auth/devstorage.read_write";
    private static final long UPLOAD_EXPIRY_SECONDS = 24 * 60 * 60;

    @ConfigProperty(name = "anki.mokuro.bucket")
    String bucketName;

    @ConfigProperty(name = "anki.mokuro.quota-bytes")
    long quotaBytes;

    @ConfigProperty(name = "anki.mokuro.gcs.endpoint", defaultValue = "https://storage.googleapis.com")
    String gcsEndpoint;

    @Inject
    Firestore firestore;

    @Inject
    ObjectMapper objectMapper;

    private Storage storage;
    private GoogleCredentials credentials;
    private final HttpClient httpClient = HttpClient.newHttpClient();

    @PostConstruct
    void initialize() {
        if (bucketName == null || bucketName.isBlank()) {
            throw new IllegalStateException("La configuration anki.mokuro.bucket est obligatoire en production.");
        }

        if (quotaBytes <= 0) {
            throw new IllegalStateException("La configuration anki.mokuro.quota-bytes doit être positive.");
        }
        URI endpoint = configuredGcsEndpoint();
        storage = StorageOptions.newBuilder().setHost(endpoint.toString()).build().getService();
        try {
            credentials = GoogleCredentials.getApplicationDefault()
                    .createScoped(List.of(STORAGE_SCOPE));
        } catch (IOException e) {
            throw new IllegalStateException("Impossible de charger les identifiants Google Cloud.", e);
        }
    }

    private String targetId(String path) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(path.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 n’est pas disponible.", e);
        }
    }

    @Override
    public UploadSession beginUpload(String ownerId, String mokuroPath, List<FileDescriptor> files) {
        MokuroVolumeSupport.UploadManifest manifest = MokuroVolumeSupport.validateManifest(mokuroPath, files);
        cleanupExpiredUploads(ownerId);
        String uploadId = UUID.randomUUID().toString();
        DocumentReference owner = ownerDocument(ownerId);
        DocumentReference upload = uploads(ownerId).document(uploadId);
        Map<String, Object> uploadData = new HashMap<>();
        uploadData.put("mokuroPath", manifest.mokuroPath());
        uploadData.put("files", manifest.files().stream()
                .map(file -> Map.of("path", file.path(), "sizeBytes", file.sizeBytes()))
                .toList());
        uploadData.put("totalBytes", manifest.totalBytes());
        uploadData.put("createdAt", timestamp(Instant.now()));
        uploadData.put("expiresAt", timestamp(Instant.now().plusSeconds(UPLOAD_EXPIRY_SECONDS)));
        uploadData.put("status", "pending");

        runTransaction(transaction -> {
            DocumentSnapshot ownerSnapshot = transaction.get(owner).get();
            long usedBytes = numeric(ownerSnapshot.get("usedBytes"));
            long reservedBytes = numeric(ownerSnapshot.get("reservedBytes"));
            if (manifest.totalBytes() > quotaBytes - usedBytes - reservedBytes) {
                throw new MokuroQuotaExceededException(usedBytes + reservedBytes, manifest.totalBytes(), quotaBytes);
            }
            transaction.set(owner, Map.of(
                    "usedBytes", usedBytes,
                    "reservedBytes", reservedBytes + manifest.totalBytes()
            ));
            transaction.create(upload, uploadData);
            return null;
        }, "Impossible de réserver l’espace du volume Mokuro.");

        return new UploadSession(uploadId, manifest.totalBytes());
    }

    @Override
    public UploadTarget createUploadTarget(String ownerId, String uploadId, String path) {
        PendingUpload upload = loadUpload(ownerId, uploadId);
        String normalized = MokuroVolumeSupport.normalizeObjectPath(path);
        FileDescriptor descriptor = upload.files().stream()
                .filter(file -> file.path().equals(normalized))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Ce fichier ne fait pas partie du volume."));
        String objectName = objectName(ownerId, uploadId, normalized);
        DocumentReference uploadRef = uploads(ownerId).document(uploadId);
        DocumentReference targetRef = targets(ownerId, uploadId).document(targetId(normalized));
        TargetClaim claim = runTransaction(transaction -> {
            DocumentSnapshot uploadSnapshot = transaction.get(uploadRef).get();
            if (!uploadSnapshot.exists() || !"pending".equals(uploadSnapshot.getString("status"))) {
                throw new IllegalArgumentException("L’import Mokuro n’est plus actif.");
            }
            DocumentSnapshot targetSnapshot = transaction.get(targetRef).get();
            if (targetSnapshot.exists()) {
                String existingUrl = targetSnapshot.getString("sessionUrl");
                if (existingUrl != null && !existingUrl.isBlank()) {
                    return new TargetClaim(false, existingUrl);
                }
                Timestamp createdAt = targetSnapshot.getTimestamp("createdAt");
                if (createdAt != null
                        && createdAt.toDate().toInstant().plusSeconds(600).isAfter(Instant.now())) {
                    throw new IllegalStateException("La destination de téléversement est déjà en préparation.");
                }
            }
            transaction.set(targetRef, Map.of(
                    "path", normalized,
                    "status", "creating",
                    "createdAt", timestamp(Instant.now())
            ));
            return new TargetClaim(true, null);
        }, "Impossible de réserver la destination du fichier Mokuro.");
        if (!claim.created()) {
            return new UploadTarget(normalized, claim.sessionUrl());
        }

        String sessionUrl = null;
        try {
            sessionUrl = startResumableUpload(objectName, descriptor.sizeBytes());
            String createdSessionUrl = sessionUrl;
            boolean uploadStillPending = runTransaction(transaction -> {
                DocumentSnapshot uploadSnapshot = transaction.get(uploadRef).get();
                if (!uploadSnapshot.exists() || !"pending".equals(uploadSnapshot.getString("status"))) {
                    transaction.delete(targetRef);
                    return false;
                }
                transaction.set(targetRef, Map.of(
                        "path", normalized,
                        "status", "ready",
                        "sessionUrl", createdSessionUrl,
                        "createdAt", timestamp(Instant.now())
                ));
                return true;
            }, "Impossible de confirmer la destination du fichier Mokuro.");
            if (!uploadStillPending) {
                revokeUploadSession(sessionUrl);
                throw new IllegalArgumentException("L’import Mokuro a été annulé.");
            }
            return new UploadTarget(normalized, sessionUrl);
        } catch (RuntimeException e) {
            if (sessionUrl != null) {
                try {
                    revokeUploadSession(sessionUrl);
                } catch (RuntimeException cleanupError) {
                    e.addSuppressed(cleanupError);
                }
            }
            try {
                await(targetRef.delete(), "Impossible de libérer la destination d’import.");
            } catch (RuntimeException cleanupError) {
                e.addSuppressed(cleanupError);
            }
            throw e;
        }
    }

    @Override
    public void uploadFile(String ownerId, String uploadId, String path, InputStream content) {
        throw new UnsupportedOperationException("Les fichiers sont téléversés directement vers Google Cloud Storage.");
    }

    @Override
    public MokuroVolume completeUpload(String ownerId, String uploadId) {
        PendingUpload upload = loadUpload(ownerId, uploadId);
        Set<String> expectedPaths = new LinkedHashSet<>();
        long actualSize = 0;
        for (FileDescriptor file : upload.files()) {
            String normalized = MokuroVolumeSupport.normalizeObjectPath(file.path());
            Blob blob = storage.get(bucketName, objectName(ownerId, uploadId, normalized));
            if (blob == null || blob.getSize() == null || blob.getSize() != file.sizeBytes()) {
                throw new IllegalArgumentException("Un ou plusieurs fichiers du volume sont absents ou incomplets.");
            }
            expectedPaths.add(normalized);
            actualSize += blob.getSize();
        }

        Blob mokuroBlob = storage.get(bucketName, objectName(ownerId, uploadId, upload.mokuroPath()));
        if (mokuroBlob == null || mokuroBlob.getSize() == null || mokuroBlob.getSize() > MokuroVolumeSupport.MAX_MOKURO_FILE_BYTES) {
            throw new IllegalArgumentException("Le fichier .mokuro est absent ou dépasse la taille maximale.");
        }

        byte[] mokuroContent = storage.readAllBytes(mokuroBlob.getBlobId());
        MokuroVolumeSupport.ParsedDocument document = MokuroVolumeSupport.parseMokuro(
                objectMapper, mokuroContent, upload.mokuroPath()
        );
        validateImageReferences(document, expectedPaths);

        long totalActualSize = actualSize;
        Instant createdAt = Instant.now();
        MokuroVolume volume = new MokuroVolume(
                uploadId,
                document.title(),
                document.volume(),
                upload.mokuroPath(),
                document.pageCount(),
                totalActualSize,
                upload.files().size(),
                0,
                document.titleUuid(),
                document.volumeUuid(),
                MokuroVolumeSupport.sha256Hex(mokuroContent),
                createdAt
        );
        DocumentReference owner = ownerDocument(ownerId);
        DocumentReference uploadRef = uploads(ownerId).document(uploadId);
        DocumentReference volumeRef = volumes(ownerId).document(uploadId);

        runTransaction(transaction -> {
            DocumentSnapshot ownerSnapshot = transaction.get(owner).get();
            DocumentSnapshot uploadSnapshot = transaction.get(uploadRef).get();
            DocumentSnapshot volumeSnapshot = transaction.get(volumeRef).get();
            if (!uploadSnapshot.exists()
                    || !"pending".equals(uploadSnapshot.getString("status"))
                    || volumeSnapshot.exists()) {
                throw new IllegalArgumentException("L’import Mokuro est introuvable ou déjà finalisé.");
            }
            long usedBytes = numeric(ownerSnapshot.get("usedBytes"));
            long reservedBytes = numeric(ownerSnapshot.get("reservedBytes"));
            long reservedForUpload = numeric(uploadSnapshot.get("totalBytes"));
            if (reservedForUpload != upload.totalBytes() || totalActualSize > reservedForUpload) {
                throw new IllegalStateException("Le quota réservé pour le volume Mokuro est incohérent.");
            }
            transaction.set(owner, Map.of(
                    "usedBytes", usedBytes + totalActualSize,
                    "reservedBytes", Math.max(0, reservedBytes - reservedForUpload)
            ));
            transaction.create(volumeRef, volumeData(volume));
            transaction.delete(uploadRef);
            return null;
        }, "Impossible de finaliser le volume Mokuro.");
        deleteTargetDocuments(ownerId, uploadId);
        return volume;
    }

    @Override
    public void cancelUpload(String ownerId, String uploadId) {
        Optional<PendingUpload> upload = getPendingUpload(ownerId, uploadId);
        if (upload.isEmpty()) return;
        DocumentReference uploadRef = uploads(ownerId).document(uploadId);
        boolean markedForCancellation = runTransaction(transaction -> {
            DocumentSnapshot snapshot = transaction.get(uploadRef).get();
            if (!snapshot.exists()) return false;
            transaction.update(uploadRef, "status", "canceling");
            return true;
        }, "Impossible de préparer l’annulation de l’import Mokuro.");
        if (!markedForCancellation) return;
        revokeActiveTargets(ownerId, upload.get());
        deleteObjects(objectPrefix(ownerId, uploadId));
        DocumentReference owner = ownerDocument(ownerId);
        runTransaction(transaction -> {
            DocumentSnapshot ownerSnapshot = transaction.get(owner).get();
            DocumentSnapshot uploadSnapshot = transaction.get(uploadRef).get();
            if (!uploadSnapshot.exists()) return null;
            long usedBytes = numeric(ownerSnapshot.get("usedBytes"));
            long reservedBytes = numeric(ownerSnapshot.get("reservedBytes"));
            long reservedForUpload = numeric(uploadSnapshot.get("totalBytes"));
            transaction.set(owner, Map.of(
                    "usedBytes", usedBytes,
                    "reservedBytes", Math.max(0, reservedBytes - reservedForUpload)
            ));
            transaction.delete(uploadRef);
            return null;
        }, "Impossible de libérer l’espace réservé à l’import Mokuro.");
        deleteTargetDocuments(ownerId, uploadId);
    }

    @Override
    public Library list(String ownerId) {
        cleanupExpiredUploads(ownerId);
        retryDeletingVolumes(ownerId);
        DocumentSnapshot owner = get(ownerDocument(ownerId));
        List<MokuroVolume> items = getQuery(volumes(ownerId).get()).getDocuments().stream()
                .filter(snapshot -> !isDeleting(snapshot))
                .map(snapshot -> withMokuroSha256(ownerId, snapshot))
                .sorted(Comparator.comparing(MokuroVolume::createdAt).reversed())
                .toList();
        return new Library(
                items,
                numeric(owner.get("usedBytes")),
                numeric(owner.get("reservedBytes")),
                quotaBytes
        );
    }

    @Override
    public Optional<MokuroVolume> get(String ownerId, String volumeId) {
        if (!isUuid(volumeId)) return Optional.empty();
        DocumentSnapshot snapshot = get(volumes(ownerId).document(volumeId).get());
        return snapshot.exists() && !isDeleting(snapshot)
                ? Optional.of(withMokuroSha256(ownerId, snapshot))
                : Optional.empty();
    }

    @Override
    public InputStream openFile(String ownerId, String volumeId, String path) {
        MokuroVolume volume = get(ownerId, volumeId)
                .orElseThrow(MokuroNotFoundException::new);
        String normalized = MokuroVolumeSupport.resolveRequestedPath(path);
        Blob blob = storage.get(bucketName, objectName(ownerId, volume.id(), normalized));
        if (blob == null) {
            throw new MokuroNotFoundException();
        }
        return Channels.newInputStream(blob.reader());
    }

    @Override
    public void updateLastPage(String ownerId, String volumeId, int lastPage) {
        MokuroVolume volume = get(ownerId, volumeId)
                .orElseThrow(MokuroNotFoundException::new);
        int normalizedPage = Math.max(0, Math.min(lastPage, Math.max(0, volume.pageCount() - 1)));
        update(volumes(ownerId).document(volumeId), Map.of("lastPage", normalizedPage));
    }

    @Override
    public boolean delete(String ownerId, String volumeId) {
        if (!markVolumeDeleting(ownerId, volumeId)) return false;
        finishVolumeDeletion(ownerId, volumeId);
        return true;
    }

    @Scheduled(every = "5m", delayed = "30s", concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void retryDeletingVolumes() {
        List<QueryDocumentSnapshot> owners = getQuery(firestore.collection(ROOT_COLLECTION).get()).getDocuments();
        for (QueryDocumentSnapshot owner : owners) {
            retryDeletingVolumes(owner.getId());
        }
    }

    private void retryDeletingVolumes(String ownerId) {
        List<QueryDocumentSnapshot> deletingVolumes = getQuery(
                volumes(ownerId).whereEqualTo(DELETION_STATUS_FIELD, DELETING_STATUS).get()
        ).getDocuments();
        for (QueryDocumentSnapshot volume : deletingVolumes) {
            try {
                finishVolumeDeletion(ownerId, volume.getId());
            } catch (RuntimeException e) {
                LOG.errorf(e, "Failed to resume Mokuro volume deletion %s for owner %s",
                        volume.getId(), ownerId);
            }
        }
    }

    private boolean markVolumeDeleting(String ownerId, String volumeId) {
        if (!isUuid(volumeId)) return false;
        DocumentReference volumeRef = volumes(ownerId).document(volumeId);
        return runTransaction(transaction -> {
            DocumentSnapshot volumeSnapshot = transaction.get(volumeRef).get();
            if (!volumeSnapshot.exists()) return false;
            String deletionStatus = volumeSnapshot.getString(DELETION_STATUS_FIELD);
            if (deletionStatus == null || deletionStatus.isBlank()) {
                transaction.update(volumeRef, DELETION_STATUS_FIELD, DELETING_STATUS);
            } else if (!DELETING_STATUS.equals(deletionStatus)) {
                throw new IllegalStateException("Le volume Mokuro a un état de suppression inconnu.");
            }
            return true;
        }, "Impossible de marquer le volume Mokuro pour suppression.");
    }

    private void finishVolumeDeletion(String ownerId, String volumeId) {
        DocumentReference volumeRef = volumes(ownerId).document(volumeId);
        DocumentSnapshot volumeSnapshot = get(volumeRef.get());
        if (!volumeSnapshot.exists()) return;
        if (!isDeleting(volumeSnapshot)) {
            throw new IllegalStateException("Le volume Mokuro n’est pas marqué pour suppression.");
        }

        deleteObjects(objectPrefix(ownerId, volumeId));
        DocumentReference owner = ownerDocument(ownerId);
        runTransaction(transaction -> {
            DocumentSnapshot ownerSnapshot = transaction.get(owner).get();
            DocumentSnapshot currentVolume = transaction.get(volumeRef).get();
            if (!currentVolume.exists()) return null;
            if (!isDeleting(currentVolume)) {
                throw new IllegalStateException("Le volume Mokuro n’est pas marqué pour suppression.");
            }
            long usedBytes = numeric(ownerSnapshot.get("usedBytes"));
            long sizeBytes = numeric(currentVolume.get("sizeBytes"));
            transaction.set(owner, Map.of(
                    "usedBytes", Math.max(0, usedBytes - sizeBytes),
                    "reservedBytes", numeric(ownerSnapshot.get("reservedBytes"))
            ));
            transaction.delete(volumeRef);
            return null;
        }, "Impossible de supprimer le volume Mokuro.");
    }

    private boolean isDeleting(DocumentSnapshot snapshot) {
        return DELETING_STATUS.equals(snapshot.getString(DELETION_STATUS_FIELD));
    }

    private String startResumableUpload(String objectName, long sizeBytes) {
        try {
            credentials.refreshIfExpired();
            String token = credentials.getAccessToken().getTokenValue();
            String body = objectMapper.writeValueAsString(Map.of(
                    "name", objectName,
                    "contentType", "application/octet-stream"
            ));
            URI endpoint = configuredGcsEndpoint();
            URI uri = URI.create(endpoint.toString().replaceAll("/+$", "")
                    + "/upload/storage/v1/b/"
                    + URLEncoder.encode(bucketName, StandardCharsets.UTF_8)
                    + "/o?uploadType=resumable");
            HttpRequest request = HttpRequest.newBuilder(uri)
                    .header("Authorization", "Bearer " + token)
                    .header("Content-Type", "application/json; charset=UTF-8")
                    .header("X-Upload-Content-Type", "application/octet-stream")
                    .header("X-Upload-Content-Length", Long.toString(sizeBytes))
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();
            HttpResponse<Void> response = httpClient.send(request, HttpResponse.BodyHandlers.discarding());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IllegalStateException("Google Cloud Storage a refusé de créer une session d’import.");
            }
            String location = response.headers().firstValue("Location")
                    .orElseThrow(() -> new IllegalStateException("Google Cloud Storage n’a pas fourni d’URL d’import."));
            URI sessionUri = URI.create(location);
            if (!sameOrigin(endpoint, sessionUri)
                    || sessionUri.getUserInfo() != null
                    || sessionUri.getFragment() != null) {
                throw new IllegalStateException("Google Cloud Storage a fourni une URL d’import invalide.");
            }
            return sessionUri.toString();
        } catch (IOException e) {
            throw new UncheckedIOException("Impossible de créer une session d’import Google Cloud Storage.", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("La création de la session d’import a été interrompue.", e);
        }
    }

    private URI configuredGcsEndpoint() {
        URI endpoint;
        try {
            endpoint = URI.create(gcsEndpoint);
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("L’URL de l’endpoint Google Cloud Storage est invalide.", e);
        }
        String scheme = endpoint.getScheme();
        boolean secureEndpoint = "https".equalsIgnoreCase(scheme);
        boolean localEmulator = "http".equalsIgnoreCase(scheme)
                && ("localhost".equalsIgnoreCase(endpoint.getHost()) || "127.0.0.1".equals(endpoint.getHost()));
        if (endpoint.getHost() == null
                || endpoint.getUserInfo() != null
                || endpoint.getQuery() != null
                || endpoint.getFragment() != null
                || (!secureEndpoint && !localEmulator)) {
            throw new IllegalStateException("L’URL de l’endpoint Google Cloud Storage est invalide.");
        }
        return endpoint;
    }

    private boolean sameOrigin(URI expected, URI actual) {
        return expected.getScheme() != null
                && expected.getScheme().equalsIgnoreCase(actual.getScheme())
                && expected.getHost() != null
                && expected.getHost().equalsIgnoreCase(actual.getHost())
                && effectivePort(expected) == effectivePort(actual);
    }

    private int effectivePort(URI uri) {
        if (uri.getPort() != -1) return uri.getPort();
        if ("https".equalsIgnoreCase(uri.getScheme())) return 443;
        if ("http".equalsIgnoreCase(uri.getScheme())) return 80;
        return -1;
    }

    private void validateImageReferences(MokuroVolumeSupport.ParsedDocument document, Set<String> paths) {
        for (List<String> candidates : document.imageCandidates()) {
            if (candidates.stream().noneMatch(paths::contains)) {
                throw new IllegalArgumentException("Une image référencée par le fichier .mokuro est absente.");
            }
        }
    }

    private PendingUpload loadUpload(String ownerId, String uploadId) {
        if (!isUuid(uploadId)) {
            throw new IllegalArgumentException("Import Mokuro introuvable.");
        }
        PendingUpload upload = getPendingUpload(ownerId, uploadId)
                .orElseThrow(() -> new IllegalArgumentException("Import Mokuro introuvable ou expiré."));
        if (!upload.expiresAt().isAfter(Instant.now())) {
            cancelUpload(ownerId, uploadId);
            throw new IllegalArgumentException("L’import Mokuro a expiré.");
        }
        if (!"pending".equals(upload.status())) {
            throw new IllegalArgumentException("L’import Mokuro n’est plus actif.");
        }
        return upload;
    }

    private Optional<PendingUpload> getPendingUpload(String ownerId, String uploadId) {
        if (!isUuid(uploadId)) return Optional.empty();
        DocumentSnapshot snapshot = get(uploads(ownerId).document(uploadId).get());
        return snapshot.exists() ? Optional.of(toPendingUpload(snapshot)) : Optional.empty();
    }

    private void cleanupExpiredUploads(String ownerId) {
        List<QueryDocumentSnapshot> snapshots = getQuery(uploads(ownerId).get()).getDocuments();
        Instant now = Instant.now();
        for (QueryDocumentSnapshot snapshot : snapshots) {
            Timestamp expiresAt = snapshot.getTimestamp("expiresAt");
            if ("canceling".equals(snapshot.getString("status"))
                    || (expiresAt != null && expiresAt.toDate().toInstant().isBefore(now))) {
                cancelUpload(ownerId, snapshot.getId());
            }
        }
    }

    private void revokeActiveTargets(String ownerId, PendingUpload upload) {
        List<QueryDocumentSnapshot> targetSnapshots = getQuery(targets(ownerId, upload.id()).get()).getDocuments();
        for (QueryDocumentSnapshot target : targetSnapshots) {
            String sessionUrl = target.getString("sessionUrl");
            String path = target.getString("path");
            if (sessionUrl == null || path == null) continue;
            if (storage.get(bucketName, objectName(ownerId, upload.id(), path)) == null) {
                revokeUploadSession(sessionUrl);
            }
        }
    }

    private void revokeUploadSession(String sessionUrl) {
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(sessionUrl))
                    .DELETE()
                    .build();
            HttpResponse<Void> response = httpClient.send(request, HttpResponse.BodyHandlers.discarding());
            int status = response.statusCode();
            if ((status < 200 || status >= 300) && status != 404 && status != 410 && status != 499) {
                throw new IllegalStateException("Google Cloud Storage n’a pas pu annuler une session d’import.");
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Impossible d’annuler une session Google Cloud Storage.", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("L’annulation de la session d’import a été interrompue.", e);
        }
    }

    private void deleteTargetDocuments(String ownerId, String uploadId) {
        List<QueryDocumentSnapshot> snapshots = getQuery(targets(ownerId, uploadId).get()).getDocuments();
        for (int start = 0; start < snapshots.size(); start += 450) {
            var batch = firestore.batch();
            snapshots.subList(start, Math.min(start + 450, snapshots.size()))
                    .forEach(snapshot -> batch.delete(snapshot.getReference()));
            try {
                batch.commit().get();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                LOG.error("Interrupted while deleting Mokuro upload targets", e);
                return;
            } catch (ExecutionException e) {
                LOG.error("Failed to delete Mokuro upload targets", e.getCause());
                return;
            }
        }
    }

    private PendingUpload toPendingUpload(DocumentSnapshot snapshot) {
        List<FileDescriptor> files = new ArrayList<>();
        Object rawFiles = snapshot.get("files");
        if (rawFiles instanceof List<?> fileList) {
            for (Object item : fileList) {
                if (!(item instanceof Map<?, ?> file)) continue;
                files.add(new FileDescriptor(
                        String.valueOf(file.get("path")),
                        numeric(file.get("sizeBytes"))
                ));
            }
        }
        return new PendingUpload(
                snapshot.getId(),
                value(snapshot.getString("mokuroPath")),
                List.copyOf(files),
                numeric(snapshot.get("totalBytes")),
                instant(snapshot.getTimestamp("expiresAt")),
                value(snapshot.getString("status"))
        );
    }

    private Map<String, Object> volumeData(MokuroVolume volume) {
        Map<String, Object> data = new HashMap<>();
        data.put("title", volume.title());
        data.put("volume", volume.volume());
        data.put("mokuroPath", volume.mokuroPath());
        data.put("pageCount", volume.pageCount());
        data.put("sizeBytes", volume.sizeBytes());
        data.put("fileCount", volume.fileCount());
        data.put("lastPage", volume.lastPage());
        data.put("titleUuid", volume.titleUuid());
        data.put("volumeUuid", volume.volumeUuid());
        data.put("mokuroSha256", volume.mokuroSha256());
        data.put("createdAt", timestamp(volume.createdAt()));
        return data;
    }

    private MokuroVolume toVolume(QueryDocumentSnapshot snapshot) {
        return toVolume((DocumentSnapshot) snapshot);
    }

    private MokuroVolume toVolume(DocumentSnapshot snapshot) {
        return new MokuroVolume(
                snapshot.getId(),
                value(snapshot.getString("title")),
                value(snapshot.getString("volume")),
                value(snapshot.getString("mokuroPath")),
                Math.toIntExact(numeric(snapshot.get("pageCount"))),
                numeric(snapshot.get("sizeBytes")),
                Math.toIntExact(numeric(snapshot.get("fileCount"))),
                Math.toIntExact(numeric(snapshot.get("lastPage"))),
                value(snapshot.getString("titleUuid")),
                value(snapshot.getString("volumeUuid")),
                value(snapshot.getString("mokuroSha256")),
                instant(snapshot.getTimestamp("createdAt"))
        );
    }

    private MokuroVolume withMokuroSha256(String ownerId, DocumentSnapshot snapshot) {
        MokuroVolume volume = toVolume(snapshot);
        if (!volume.mokuroSha256().isBlank()) {
            return volume;
        }
        Blob blob = storage.get(bucketName, objectName(ownerId, volume.id(), volume.mokuroPath()));
        if (blob == null || blob.getSize() == null || blob.getSize() > MokuroVolumeSupport.MAX_MOKURO_FILE_BYTES) {
            throw new IllegalStateException("Le fichier .mokuro associé au volume est introuvable ou trop volumineux.");
        }
        String sha256 = MokuroVolumeSupport.sha256Hex(storage.readAllBytes(blob.getBlobId()));
        update(volumes(ownerId).document(volume.id()), Map.of("mokuroSha256", sha256));
        return volume.withMokuroSha256(sha256);
    }

    private CollectionReference volumes(String ownerId) {
        return ownerDocument(ownerId).collection(VOLUMES_COLLECTION);
    }

    private CollectionReference uploads(String ownerId) {
        return ownerDocument(ownerId).collection(UPLOADS_COLLECTION);
    }

    private CollectionReference targets(String ownerId, String uploadId) {
        return uploads(ownerId).document(uploadId).collection(TARGETS_COLLECTION);
    }

    private DocumentReference ownerDocument(String ownerId) {
        return firestore.collection(ROOT_COLLECTION).document(ownerId);
    }

    private String objectPrefix(String ownerId, String volumeId) {
        return "mokuro/" + ownerId + "/volumes/" + volumeId + "/";
    }

    private String objectName(String ownerId, String volumeId, String path) {
        return objectPrefix(ownerId, volumeId) + path;
    }

    private void deleteObjects(String prefix) {
        Page<Blob> page = storage.list(bucketName, Storage.BlobListOption.prefix(prefix));
        for (Blob blob : page.iterateAll()) {
            blob.delete();
        }
    }

    private DocumentSnapshot get(com.google.api.core.ApiFuture<DocumentSnapshot> future) {
        return await(future, "Impossible de lire les métadonnées Mokuro.");
    }

    private DocumentSnapshot get(DocumentReference reference) {
        return get(reference.get());
    }

    private QuerySnapshot getQuery(com.google.api.core.ApiFuture<QuerySnapshot> future) {
        return await(future, "Impossible de lister les métadonnées Mokuro.");
    }

    private <T> T await(com.google.api.core.ApiFuture<T> future, String message) {
        try {
            return future.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(message, e);
        } catch (ExecutionException e) {
            throw new IllegalStateException(message, e.getCause());
        }
    }

    private <T> T runTransaction(Transaction.Function<T> function, String message) {
        try {
            return firestore.runTransaction(function).get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(message, e);
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            if (cause instanceof RuntimeException runtimeException) throw runtimeException;
            throw new IllegalStateException(message, cause);
        }
    }

    private void update(DocumentReference reference, Map<String, Object> values) {
        await(reference.update(values), "Impossible de mettre à jour le volume Mokuro.");
    }

    private long numeric(Object value) {
        return value instanceof Number number ? number.longValue() : 0;
    }

    private String value(String value) {
        return value == null ? "" : value;
    }

    private Timestamp timestamp(Instant instant) {
        return Timestamp.ofTimeSecondsAndNanos(instant.getEpochSecond(), instant.getNano());
    }

    private Instant instant(Timestamp timestamp) {
        return timestamp == null ? Instant.EPOCH : timestamp.toDate().toInstant();
    }

    private boolean isUuid(String value) {
        try {
            UUID.fromString(value);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    private record PendingUpload(
            String id,
            String mokuroPath,
            List<FileDescriptor> files,
            long totalBytes,
            Instant expiresAt,
            String status
    ) {}

    private record TargetClaim(boolean created, String sessionUrl) {}
}
