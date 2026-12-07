package pe.sie.inventory.pos.sales;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "sales")
public class Sale {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "merchant_id", nullable = false)
    private Long merchantId;
    @Column(name = "seller_id", nullable = false)
    private Long sellerId;
    /** Clave de idempotencia enviada por el POS: reintentar la misma venta no descuenta dos veces. */
    @Column(name = "client_request_id", nullable = false, unique = true)
    private String clientRequestId;
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal total = BigDecimal.ZERO;
    @Column(nullable = false, length = 3)
    private String currency = "PEN";
    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();
    @OneToMany(mappedBy = "sale", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<SaleDetail> details = new ArrayList<>();

    protected Sale() {}

    public Sale(Long merchantId, Long sellerId, String clientRequestId) {
        this.merchantId = merchantId;
        this.sellerId = sellerId;
        this.clientRequestId = clientRequestId;
    }

    public void addDetail(SaleDetail detail) {
        detail.setSale(this);
        details.add(detail);
        total = total.add(detail.getSubtotal());
    }

    public Long getId() { return id; }
    public Long getMerchantId() { return merchantId; }
    public Long getSellerId() { return sellerId; }
    public String getClientRequestId() { return clientRequestId; }
    public BigDecimal getTotal() { return total; }
    public String getCurrency() { return currency; }
    public Instant getCreatedAt() { return createdAt; }
    public List<SaleDetail> getDetails() { return details; }
}
