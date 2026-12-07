package pe.sie.inventory.middleware.events;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "inbound_events")
public class InboundEvent {
    @Id
    @Column(name = "event_id")
    private UUID eventId;
    @Column(name = "merchant_id", nullable = false)
    private Long merchantId;
    @Column(nullable = false)
    private String sku;
    @Column(name = "event_type", nullable = false)
    private String eventType;
    @Column(name = "stock_version", nullable = false)
    private long stockVersion;
    @Column(nullable = false, length = 4000)
    private String payload;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private InboundStatus status = InboundStatus.PENDING;
    @Column(nullable = false)
    private int attempts;
    @Column(name = "next_attempt_at")
    private Instant nextAttemptAt;
    @Column(name = "last_error", length = 1000)
    private String lastError;
    /** Hay un resultado que aún no se pudo notificar a pos-api. */
    @Column(name = "ack_pending", nullable = false)
    private boolean ackPending;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected InboundEvent() {}

    public InboundEvent(UUID eventId, Long merchantId, String sku, String eventType, long stockVersion,
                        String payload, Instant now) {
        this.eventId = eventId;
        this.merchantId = merchantId;
        this.sku = sku;
        this.eventType = eventType;
        this.stockVersion = stockVersion;
        this.payload = payload;
        this.createdAt = now;
        this.updatedAt = now;
        this.nextAttemptAt = now;
    }

    public void reschedule(Instant now) {
        if (status == InboundStatus.DEAD) attempts = 0;
        status = InboundStatus.PENDING;
        nextAttemptAt = now;
        updatedAt = now;
    }

    public void succeeded(Instant now) {
        attempts++;
        status = InboundStatus.SUCCEEDED;
        lastError = null;
        nextAttemptAt = null;
        ackPending = true;
        updatedAt = now;
    }

    public void failed(String error, Instant nextAttempt, boolean dead, Instant now) {
        attempts++;
        status = dead ? InboundStatus.DEAD : InboundStatus.FAILED;
        lastError = error != null && error.length() > 1000 ? error.substring(0, 1000) : error;
        nextAttemptAt = dead ? null : nextAttempt;
        ackPending = true;
        updatedAt = now;
    }

    public void acked() { ackPending = false; }

    public UUID getEventId() { return eventId; }
    public Long getMerchantId() { return merchantId; }
    public String getSku() { return sku; }
    public String getEventType() { return eventType; }
    public long getStockVersion() { return stockVersion; }
    public String getPayload() { return payload; }
    public InboundStatus getStatus() { return status; }
    public int getAttempts() { return attempts; }
    public Instant getNextAttemptAt() { return nextAttemptAt; }
    public String getLastError() { return lastError; }
    public boolean isAckPending() { return ackPending; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
