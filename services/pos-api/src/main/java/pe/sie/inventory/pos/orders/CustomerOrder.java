package pe.sie.inventory.pos.orders;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Pedido digital (tabla {@code orders}; la clase no se llama Order por ser palabra reservada en SQL). */
@Entity
@Table(name = "orders")
public class CustomerOrder {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "merchant_id", nullable = false)
    private Long merchantId;
    @Column(name = "external_order_id", nullable = false, unique = true)
    private String externalOrderId;
    @Column(nullable = false)
    private String channel;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OrderStatus status = OrderStatus.PENDING;
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal total = BigDecimal.ZERO;
    @Column(nullable = false, length = 3)
    private String currency = "PEN";
    @Column(name = "reject_reason")
    private String rejectReason;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();
    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<OrderDetail> details = new ArrayList<>();

    protected CustomerOrder() {}

    public CustomerOrder(Long merchantId, String externalOrderId, String channel) {
        this.merchantId = merchantId;
        this.externalOrderId = externalOrderId;
        this.channel = channel;
    }

    public void addDetail(OrderDetail detail) {
        detail.setOrder(this);
        details.add(detail);
        total = total.add(detail.getSubtotal());
    }

    public void confirm() { this.status = OrderStatus.CONFIRMED; }

    public void reject(String reason) {
        this.status = OrderStatus.REJECTED;
        this.rejectReason = reason;
    }

    public Long getId() { return id; }
    public Long getMerchantId() { return merchantId; }
    public String getExternalOrderId() { return externalOrderId; }
    public String getChannel() { return channel; }
    public OrderStatus getStatus() { return status; }
    public BigDecimal getTotal() { return total; }
    public String getCurrency() { return currency; }
    public String getRejectReason() { return rejectReason; }
    public Instant getCreatedAt() { return createdAt; }
    public List<OrderDetail> getDetails() { return details; }
}
