package pe.sie.inventory.pos.audit;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "audit_logs")
public class AuditLog {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "merchant_id")
    private Long merchantId;
    @Column(nullable = false)
    private String username;
    @Column(nullable = false)
    private String action;
    @Column(nullable = false)
    private String entity;
    @Column(name = "entity_id")
    private String entityId;
    @Column(length = 1000)
    private String details;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    protected AuditLog() {}

    public AuditLog(Long merchantId, String username, String action, String entity, String entityId, String details) {
        this.merchantId = merchantId;
        this.username = username;
        this.action = action;
        this.entity = entity;
        this.entityId = entityId;
        this.details = details != null && details.length() > 1000 ? details.substring(0, 1000) : details;
    }

    public Long getId() { return id; }
    public Long getMerchantId() { return merchantId; }
    public String getUsername() { return username; }
    public String getAction() { return action; }
    public String getEntity() { return entity; }
    public String getEntityId() { return entityId; }
    public String getDetails() { return details; }
    public Instant getCreatedAt() { return createdAt; }
}
