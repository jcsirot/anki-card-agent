package org.chelonix.anki.mokuro;

import com.google.api.core.ApiFuture;
import com.google.api.core.ApiFutures;
import com.google.api.gax.paging.Page;
import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.QueryDocumentSnapshot;
import com.google.cloud.firestore.QuerySnapshot;
import com.google.cloud.firestore.Transaction;
import com.google.cloud.storage.Blob;
import com.google.cloud.storage.Storage;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GcsMokuroVolumeDeletionTest {

    private static final String OWNER_ID = "owner-id";
    private static final String VOLUME_ID = "7b72f0ab-03b0-4fb8-bdcb-231e81d536be";
    private static final long VOLUME_SIZE = 128;
    private static final String BUCKET = "mokuro-test";

    @Test
    void gcsFailureLeavesTombstoneAndQuotaForRetry() throws Exception {
        Fixture fixture = new Fixture();
        fixture.failObjectDeletion = true;

        assertThrows(IllegalStateException.class, () -> fixture.store.delete(OWNER_ID, VOLUME_ID));

        assertTrue(fixture.deleting.get());
        assertTrue(fixture.volumeExists.get());
        assertFalse(fixture.firstObjectExists.get());
        assertTrue(fixture.secondObjectExists.get());
        assertEquals(VOLUME_SIZE, fixture.usedBytes.get());

        fixture.failObjectDeletion = false;
        assertTrue(fixture.store.delete(OWNER_ID, VOLUME_ID));

        assertFalse(fixture.volumeExists.get());
        assertFalse(fixture.secondObjectExists.get());
        assertEquals(0, fixture.usedBytes.get());
        assertEquals(2, fixture.successfulObjectDeletions.get());
    }

    @Test
    void scheduledRecoveryFinishesDeletionAfterFirestoreFinalizationFailure() throws Exception {
        Fixture fixture = new Fixture();
        fixture.failFinalizationOnce = true;

        assertThrows(IllegalStateException.class, () -> fixture.store.delete(OWNER_ID, VOLUME_ID));

        assertTrue(fixture.deleting.get());
        assertTrue(fixture.volumeExists.get());
        assertFalse(fixture.firstObjectExists.get());
        assertFalse(fixture.secondObjectExists.get());
        assertEquals(VOLUME_SIZE, fixture.usedBytes.get());

        fixture.retryDeletingVolumes();

        assertFalse(fixture.volumeExists.get());
        assertEquals(0, fixture.usedBytes.get());
        assertEquals(2, fixture.successfulObjectDeletions.get());
    }

    private static final class Fixture {
        private final GcsMokuroVolumeStore store = new GcsMokuroVolumeStore();
        private final Firestore firestore = mock(Firestore.class, RETURNS_DEEP_STUBS);
        private final Storage storage = mock(Storage.class);
        private final Blob blob = mock(Blob.class);
        private final Blob secondBlob = mock(Blob.class);
        private final Page<Blob> page = mock(Page.class);
        private final DocumentReference ownerReference =
                firestore.collection("mokuroUsers").document(OWNER_ID);
        private final DocumentReference volumeReference =
                ownerReference.collection("volumes").document(VOLUME_ID);
        private final DocumentSnapshot ownerSnapshot = mock(DocumentSnapshot.class);
        private final DocumentSnapshot volumeSnapshot = mock(DocumentSnapshot.class);
        private final AtomicBoolean volumeExists = new AtomicBoolean(true);
        private final AtomicBoolean deleting = new AtomicBoolean();
        private final AtomicBoolean firstObjectExists = new AtomicBoolean(true);
        private final AtomicBoolean secondObjectExists = new AtomicBoolean(true);
        private final AtomicLong usedBytes = new AtomicLong(VOLUME_SIZE);
        private final AtomicInteger transactions = new AtomicInteger();
        private final AtomicInteger successfulObjectDeletions = new AtomicInteger();
        private boolean failObjectDeletion;
        private boolean failFinalizationOnce;

        @SuppressWarnings({"unchecked", "rawtypes"})
        private Fixture() throws Exception {
            store.firestore = firestore;
            store.bucketName = BUCKET;
            setStorage(store, storage);

            when(ownerSnapshot.exists()).thenReturn(true);
            when(ownerSnapshot.get("usedBytes")).thenAnswer(invocation -> usedBytes.get());
            when(ownerSnapshot.get("reservedBytes")).thenReturn(0L);
            when(volumeSnapshot.exists()).thenAnswer(invocation -> volumeExists.get());
            when(volumeSnapshot.getString("deletionStatus"))
                    .thenAnswer(invocation -> deleting.get() ? "deleting" : null);
            when(volumeSnapshot.get("sizeBytes")).thenReturn(VOLUME_SIZE);
            when(ownerReference.get()).thenReturn(ApiFutures.immediateFuture(ownerSnapshot));
            when(volumeReference.get()).thenReturn(ApiFutures.immediateFuture(volumeSnapshot));

            doAnswer(invocation -> {
                Transaction.Function<?> function = invocation.getArgument(0);
                int transactionNumber = transactions.incrementAndGet();
                if (failFinalizationOnce && transactionNumber == 2) {
                    return ApiFutures.immediateFailedFuture(new IllegalStateException("simulated Firestore failure"));
                }
                return executeTransaction(function);
            }).when(firestore).runTransaction(any(Transaction.Function.class));

            when(storage.list(eq(BUCKET), any(Storage.BlobListOption.class))).thenReturn(page);
            when(page.iterateAll()).thenAnswer(invocation -> {
                List<Blob> objects = new ArrayList<>();
                if (firstObjectExists.get()) objects.add(blob);
                if (secondObjectExists.get()) objects.add(secondBlob);
                return objects;
            });
            when(blob.delete()).thenAnswer(invocation -> {
                firstObjectExists.set(false);
                successfulObjectDeletions.incrementAndGet();
                return true;
            });
            when(secondBlob.delete()).thenAnswer(invocation -> {
                if (failObjectDeletion) {
                    throw new IllegalStateException("simulated GCS failure");
                }
                if (secondObjectExists.getAndSet(false)) {
                    successfulObjectDeletions.incrementAndGet();
                    return true;
                }
                return false;
            });
        }

        private ApiFuture<?> executeTransaction(Transaction.Function<?> function) throws Exception {
            Transaction transaction = mock(Transaction.class);
            when(transaction.get(any(DocumentReference.class))).thenAnswer(invocation -> {
                DocumentReference reference = invocation.getArgument(0);
                DocumentSnapshot snapshot = reference == ownerReference ? ownerSnapshot : volumeSnapshot;
                return ApiFutures.immediateFuture(snapshot);
            });
            doAnswer(invocation -> {
                deleting.set(true);
                return transaction;
            }).when(transaction).update(eq(volumeReference), eq("deletionStatus"), eq("deleting"));
            doAnswer(invocation -> {
                Map<String, Object> updates = invocation.getArgument(1);
                usedBytes.set(((Number) updates.get("usedBytes")).longValue());
                return transaction;
            }).when(transaction).set(eq(ownerReference), anyMap());
            doAnswer(invocation -> {
                volumeExists.set(false);
                return transaction;
            }).when(transaction).delete(eq(volumeReference));
            try {
                return ApiFutures.immediateFuture(function.updateCallback(transaction));
            } catch (Exception e) {
                return ApiFutures.immediateFailedFuture(e);
            }
        }

        private void configurePendingDeletionQuery() {
            QueryDocumentSnapshot ownerDocument = mock(QueryDocumentSnapshot.class);
            QueryDocumentSnapshot volumeDocument = mock(QueryDocumentSnapshot.class);
            QuerySnapshot owners = mock(QuerySnapshot.class);
            QuerySnapshot volumes = mock(QuerySnapshot.class);
            when(ownerDocument.getId()).thenReturn(OWNER_ID);
            when(volumeDocument.getId()).thenReturn(VOLUME_ID);
            when(owners.getDocuments()).thenReturn(List.of(ownerDocument));
            when(volumes.getDocuments()).thenReturn(List.of(volumeDocument));
            when(firestore.collection("mokuroUsers").get())
                    .thenReturn(ApiFutures.immediateFuture(owners));
            when(ownerReference.collection("volumes")
                    .whereEqualTo("deletionStatus", "deleting").get())
                    .thenReturn(ApiFutures.immediateFuture(volumes));
        }

        private void retryDeletingVolumes() {
            configurePendingDeletionQuery();
            store.retryDeletingVolumes();
        }
    }

    private static void setStorage(GcsMokuroVolumeStore store, Storage storage) throws Exception {
        Field field = GcsMokuroVolumeStore.class.getDeclaredField("storage");
        field.setAccessible(true);
        field.set(store, storage);
    }
}
