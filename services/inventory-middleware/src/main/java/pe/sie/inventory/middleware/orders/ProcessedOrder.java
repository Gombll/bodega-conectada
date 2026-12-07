package pe.sie.inventory.middleware.orders;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "processed_orders")
public class ProcessedOrder {
    @Id
    @Column(name = "external_order_id")
    private String externalOrderId;
    @Column(name = "merchant_id", nullable = false)
    private Long merchantId;
    @Column(nullable = false)
    private String status;
    @Column(nullable = false, length = 2000)
    private String response;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    protected ProcessedOrder() {}

    public ProcessedOrder(String externalOrderId, Long merchantId, String status, String response) {
        this.externalOrderId = externalOrderId;
        this.merchantId = merchantId;
        this.status = status;
        this.response = response;
    }

    public String getExternalOrderId() { return externalOrderId; }
    public String getResponse() { return response; }
}
