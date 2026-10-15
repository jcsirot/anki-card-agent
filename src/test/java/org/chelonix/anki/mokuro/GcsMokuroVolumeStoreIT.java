package org.chelonix.anki.mokuro;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.dockerjava.api.model.ExposedPort;
import com.github.dockerjava.api.model.HostConfig;
import com.github.dockerjava.api.model.PortBinding;
import com.github.dockerjava.api.model.Ports;
import com.google.auth.Credentials;
import com.google.auth.oauth2.AccessToken;
import com.google.auth.oauth2.GoogleCredentials;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.FirestoreOptions;
import com.google.cloud.storage.BucketInfo;
import com.google.cloud.storage.Storage;
import com.google.cloud.storage.StorageOptions;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.io.IOException;
import java.lang.reflect.Field;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Testcontainers
class GcsMokuroVolumeStoreIT {

    private static final String PROJECT_ID = "anki-card-agent-it";
    private static final String BUCKET_NAME = "mokuro-it";
    private static final int GCS_PORT = 4443;
    private static final byte[] MOKURO = """
            {
              "title": "Integration Volume",
              "volume": "vol1",
              "pages": [
                {"img_path": "image1.jpg", "img_width": 800, "img_height": 1200, "blocks": []},
                {"img_path": "image2.jpg", "img_width": 800, "img_height": 1200, "blocks": []}
              ]
            }
            """.getBytes(StandardCharsets.UTF_8);
    private static final byte[] IMAGE_1 = "image-one".getBytes(StandardCharsets.UTF_8);
    private static final byte[] IMAGE_2 = "image-two".getBytes(StandardCharsets.UTF_8);
    private static final Credentials EMULATOR_CREDENTIALS = new Credentials() {
        @Override
        public String getAuthenticationType() {
            return "none";
        }

        @Override
        public Map<String, List<String>> getRequestMetadata(URI uri) {
            return Map.of();
        }

        @Override
        public boolean hasRequestMetadata() {
            return false;
        }

        @Override
        public boolean hasRequestMetadataOnly() {
            return false;
        }

        @Override
        public void refresh() {}
    };

    @Container
    private static final GenericContainer<?> FIRESTORE = new GenericContainer<>(
            DockerImageName.parse("mtlynch/firestore-emulator@sha256:74dc4be151bd8849117f00dfc0ff329be1919527261916893ef199a04a044137"))
            .withEnv("FIRESTORE_PROJECT_ID", PROJECT_ID)
            .withEnv("PORT", "8080")
            .withExposedPorts(8080)
            .waitingFor(Wait.forListeningPort());

    @Container
    private static final GenericContainer<?> GCS = new GenericContainer<>(
            DockerImageName.parse("fsouza/fake-gcs-server:1.56.1"))
            .withExposedPorts(GCS_PORT)
            .withCreateContainerCmdModifier(command -> command.withHostConfig(
                    new HostConfig().withPortBindings(new PortBinding(
                            Ports.Binding.bindPort(GCS_PORT),
                            new ExposedPort(GCS_PORT)
                    ))
            ))
            .withCommand("-scheme", "http", "-public-host", "localhost:" + GCS_PORT)
            .waitingFor(Wait.forListeningPort());

    private static Firestore firestore;
    private static Storage storage;
    private GcsMokuroVolumeStore store;
    private String ownerId;

    @BeforeAll
    static void startClients() {
        firestore = FirestoreOptions.newBuilder()
                .setProjectId(PROJECT_ID)
                .setHost(FIRESTORE.getHost() + ":" + FIRESTORE.getMappedPort(8080))
                .setCredentials(EMULATOR_CREDENTIALS)
                .build()
                .getService();
        storage = StorageOptions.newBuilder()
                .setProjectId(PROJECT_ID)
                .setHost("http://localhost:" + GCS_PORT)
                .setCredentials(EMULATOR_CREDENTIALS)
                .build()
                .getService();
        storage.create(BucketInfo.of(BUCKET_NAME));
    }

    @AfterAll
    static void closeClients() throws Exception {
        storage.close();
        firestore.close();
    }

    @BeforeEach
    void createStore() throws Exception {
        ownerId = UUID.randomUUID().toString();
        store = new GcsMokuroVolumeStore();
        store.firestore = firestore;
        store.objectMapper = new ObjectMapper();
        store.bucketName = BUCKET_NAME;
        store.quotaBytes = 10_000;
        store.gcsEndpoint = "http://localhost:" + GCS_PORT;
        setField(store, "storage", storage);
        setField(store, "credentials", GoogleCredentials.create(new AccessToken(
                "emulator-token",
                Date.from(Instant.now().plusSeconds(3600))
        )));
    }

    @Test
    void uploadsReadsTracksProgressAndDeletesVolumeAcrossBothEmulators() throws Exception {
        long expectedBytes = MOKURO.length + IMAGE_1.length + IMAGE_2.length;
        MokuroVolumeStore.UploadSession upload = store.beginUpload(ownerId, "vol1.mokuro", List.of(
                new MokuroVolumeStore.FileDescriptor("vol1.mokuro", MOKURO.length),
                new MokuroVolumeStore.FileDescriptor("vol1/image1.jpg", IMAGE_1.length),
                new MokuroVolumeStore.FileDescriptor("vol1/image2.jpg", IMAGE_2.length)
        ));
        assertEquals(expectedBytes, store.list(ownerId).reservedBytes());

        put(store.createUploadTarget(ownerId, upload.id(), "vol1.mokuro").url(), MOKURO);
        put(store.createUploadTarget(ownerId, upload.id(), "vol1/image1.jpg").url(), IMAGE_1);
        put(store.createUploadTarget(ownerId, upload.id(), "vol1/image2.jpg").url(), IMAGE_2);

        MokuroVolume volume = store.completeUpload(ownerId, upload.id());

        assertEquals("Integration Volume", volume.title());
        assertEquals(2, volume.pageCount());
        assertEquals(expectedBytes, store.list(ownerId).usedBytes());
        assertEquals(0, store.list(ownerId).reservedBytes());
        assertTrue(store.get(ownerId, volume.id()).isPresent());
        assertTrue(store.get("another-user", volume.id()).isEmpty());
        assertEquals("image-one", new String(
                store.openFile(ownerId, volume.id(), "vol1/image1.jpg").readAllBytes(),
                StandardCharsets.UTF_8
        ));

        store.updateLastPage(ownerId, volume.id(), 1);
        assertEquals(1, store.get(ownerId, volume.id()).orElseThrow().lastPage());

        assertTrue(store.delete(ownerId, volume.id()));
        assertFalse(store.delete(ownerId, volume.id()));
        assertEquals(0, store.list(ownerId).usedBytes());
        assertEquals(0, store.list(ownerId).reservedBytes());
    }

    @Test
    void enforcesQuotaAndReleasesReservationWhenUploadIsCancelled() {
        store.quotaBytes = MOKURO.length;
        MokuroVolumeStore.UploadSession upload = store.beginUpload(ownerId, "vol1.mokuro", List.of(
                new MokuroVolumeStore.FileDescriptor("vol1.mokuro", MOKURO.length)
        ));

        assertEquals(MOKURO.length, store.list(ownerId).reservedBytes());
        assertThrows(MokuroQuotaExceededException.class, () ->
                store.beginUpload(ownerId, "vol2.mokuro", List.of(
                        new MokuroVolumeStore.FileDescriptor("vol2.mokuro", 1)
                )));

        store.cancelUpload(ownerId, upload.id());

        assertEquals(0, store.list(ownerId).reservedBytes());
        assertEquals(0, store.list(ownerId).usedBytes());
    }

    private static void put(String url, byte[] content) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .header("Content-Type", "application/octet-stream")
                .header("Content-Range", "bytes 0-" + (content.length - 1) + "/" + content.length)
                .PUT(HttpRequest.BodyPublishers.ofByteArray(content))
                .build();
        HttpResponse<Void> response = HttpClient.newHttpClient()
                .send(request, HttpResponse.BodyHandlers.discarding());
        assertTrue(response.statusCode() >= 200 && response.statusCode() < 300,
                "GCS emulator rejected resumable upload with HTTP " + response.statusCode());
    }

    private static void setField(GcsMokuroVolumeStore target, String name, Object value) throws Exception {
        Field field = GcsMokuroVolumeStore.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }
}
