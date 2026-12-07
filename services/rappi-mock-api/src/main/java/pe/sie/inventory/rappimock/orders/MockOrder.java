package pe.sie.inventory.rappimock.orders;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "mock_orders")
public class MockOrder {
    public enum Status { PENDING, CONFIRMED, REJECTED, ERROR }

    @Id
    @Column(name = "external_order_id")
    private String externalOrderId;
    @Column(name = "merchant_id", nullable = false)
    private Long merchantId;
    @Column(nullable = false, length = 2000)
    private String items;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status = Status.PENDING;
    @Column(precision = 12, scale = 2)
    private BigDecimal total;
    @Column(name = "pos_order_id")
    private Long posOrderId;
    @Column(length = 500)
    private String reason;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    protected MockOrder() {}

    public MockOrder(String externalOrderId, Long merchantId, String items) {
        this.externalOrderId = externalOrderId;
        this.merchantId = merchantId;
        this.items = items;
    }

    public void resolve(Status status, BigDecimal total, Long posOrderId, String reason) {
        this.status = status;
        this.total = total;
        this.posOrderId = posOrderId;
        this.reason = reason != null && reason.length() > 500 ? reason.substring(0, 500) : reason;
        this.updatedAt = Instant.now();
    }

    public String getExternalOrderId() { return externalOrderId; }
    public Long getMerchantId() { return merchantId; }
    public String getItems() { return items; }
    public Status getStatus() { return status; }
    public BigDecimal getTotal() { return total; }
    public Long getPosOrderId() { return posOrderId; }
    public String getReason() { return reason; }
    public Instant getCreatedAt() { return createdAt; }
}
