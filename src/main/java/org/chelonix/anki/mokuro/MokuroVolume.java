package org.chelonix.anki.mokuro;

import java.time.Instant;

public record MokuroVolume(
        String id,
        String title,
        String volume,
        String mokuroPath,
        int pageCount,
        long sizeBytes,
        int fileCount,
        int lastPage,
        String titleUuid,
        String volumeUuid,
        String mokuroSha256,
        Instant createdAt
) {
    public MokuroVolume withMokuroSha256(String sha256) {
        return new MokuroVolume(
                id,
                title,
                volume,
                mokuroPath,
                pageCount,
                sizeBytes,
                fileCount,
                lastPage,
                titleUuid,
                volumeUuid,
                sha256,
                createdAt
        );
    }
}
