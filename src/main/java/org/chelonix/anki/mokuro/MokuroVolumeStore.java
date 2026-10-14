package org.chelonix.anki.mokuro;

import java.io.InputStream;
import java.util.List;
import java.util.Optional;

public interface MokuroVolumeStore {

    record FileDescriptor(String path, long sizeBytes) {}
    record UploadTarget(String path, String url) {}
    record UploadSession(String id, long reservedBytes) {}
    record Library(List<MokuroVolume> volumes, long usedBytes, long reservedBytes, long quotaBytes) {}

    UploadSession beginUpload(String ownerId, String mokuroPath, List<FileDescriptor> files);

    UploadTarget createUploadTarget(String ownerId, String uploadId, String path);

    void uploadFile(String ownerId, String uploadId, String path, InputStream content);

    MokuroVolume completeUpload(String ownerId, String uploadId);

    void cancelUpload(String ownerId, String uploadId);

    Library list(String ownerId);

    Optional<MokuroVolume> get(String ownerId, String volumeId);

    InputStream openFile(String ownerId, String volumeId, String path);

    void updateLastPage(String ownerId, String volumeId, int lastPage);

    boolean delete(String ownerId, String volumeId);
}
