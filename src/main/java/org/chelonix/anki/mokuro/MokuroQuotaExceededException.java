package org.chelonix.anki.mokuro;

public class MokuroQuotaExceededException extends RuntimeException {

    public MokuroQuotaExceededException(long usedBytes, long requestedBytes, long quotaBytes) {
        super("Le volume dépasse l’espace disponible dans votre quota.");
        this.usedBytes = usedBytes;
        this.requestedBytes = requestedBytes;
        this.quotaBytes = quotaBytes;
    }

    private final long usedBytes;
    private final long requestedBytes;
    private final long quotaBytes;

    public long usedBytes() {
        return usedBytes;
    }

    public long requestedBytes() {
        return requestedBytes;
    }

    public long quotaBytes() {
        return quotaBytes;
    }
}
