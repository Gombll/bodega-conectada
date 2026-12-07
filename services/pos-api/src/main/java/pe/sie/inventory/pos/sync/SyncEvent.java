package pe.sie.inventory.pos.sync;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

/** Fila del outbox transaccional. */
@Entity
@Table(name = "sync_events")
public class SyncEvent {
    @Id
    private UUID id;
    @Column(name = "merchant_id", nullable = false)
    private Long merchantId;
    @Column(name = "event_type", nullable = false)
    private String eventType;
    @Column(nullable = false)
    private String sku;
    @Column(nullable = false, length = 4000)
    private String payload;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SyncStatus status = SyncStatus.PENDING;
    @Column(nullable = false)
    private int attempts;
    @Column(name = "next_attempt_at")
    private Instant nextAttemptAt;
    @Column(name = "last_error", length = 1000)
    private String lastError;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
    @Column(name = "synced_at")
    private Instant syncedAt;

    protected SyncEvent() {}

    public SyncEvent(UUID id, Long merchantId, String eventType, String sku, String payload, Instant now) {
        this.id = id;
        this.merchantId = merchantId;
        this.eventType = eventType;
        this.sku = sku;
        this.payload = payload;
        this.createdAt = now;
        this.updatedAt = now;
        this.nextAttemptAt = now;
    }

    public void markSent(Instant now) {
        status = SyncStatus.SENT;
        attempts++;
        nextAttemptAt = null;
        updatedAt = now;
    }

    public void markDeliveryFailed(String error, Instant nextAttempt, Instant now) {
        status = SyncStatus.PENDING;
        attempts++;
        lastError = truncate(error);
        nextAttemptAt = nextAttempt;
        updatedAt = now;
    }

    public void markRetrying(String error, Instant now) {
        status = SyncStatus.RETRYING;
        lastError = truncate(error);
        updatedAt = now;
    }

    public void markFailed(String error, Instant now) {
        status = SyncStatus.FAILED;
        lastError = truncate(error);
        nextAttemptAt = null;
        updatedAt = now;
    }

    public void markSynced(Instant now) {
        status = SyncStatus.SYNCED;
        syncedAt = now;
        nextAttemptAt = null;
        updatedAt = now;
    }

    /** Reintento manual: vuelve al outbox para reenviarse de inmediato. */
    public void requeue(Instant now) {
        status = SyncStatus.PENDING;
        attempts = 0;
        nextAttemptAt = now;
        updatedAt = now;
    }

    private static String truncate(String s) {
        if (s == null) return null;
        return s.length() > 1000 ? s.substring(0, 1000) : s;
    }

    public UUID getId() { return id; }
    public Long getMerchantId() { return merchantId; }
    public String getEventType() { return eventType; }
    public String getSku() { return sku; }
    public String getPayload() { return payload; }
    public SyncStatus getStatus() { return status; }
    public int getAttempts() { return attempts; }
    public Instant getNextAttemptAt() { return nextAttemptAt; }
    public String getLastError() { return lastError; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Instant getSyncedAt() { return syncedAt; }
}
