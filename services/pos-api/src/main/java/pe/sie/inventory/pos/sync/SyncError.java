package pe.sie.inventory.pos.sync;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "sync_errors")
public class SyncError {
    /** DELIVERY: pos-api no pudo entregar al middleware. TARGET: el middleware no pudo actualizar Rappi. */
    public static final String STAGE_DELIVERY = "DELIVERY";
    public static final String STAGE_TARGET = "TARGET";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "sync_event_id", nullable = false)
    private UUID syncEventId;
    @Column(nullable = false)
    private String stage;
    @Column(nullable = false)
    private int attempt;
    @Column(nullable = false, length = 1000)
    private String message;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    protected SyncError() {}

    public SyncError(UUID syncEventId, String stage, int attempt, String message) {
        this.syncEventId = syncEventId;
        this.stage = stage;
        this.attempt = attempt;
        String m = message == null ? "sin detalle" : message;
        this.message = m.length() > 1000 ? m.substring(0, 1000) : m;
    }

    public Long getId() { return id; }
    public UUID getSyncEventId() { return syncEventId; }
    public String getStage() { return stage; }
    public int getAttempt() { return attempt; }
    public String getMessage() { return message; }
    public Instant getCreatedAt() { return createdAt; }
}
