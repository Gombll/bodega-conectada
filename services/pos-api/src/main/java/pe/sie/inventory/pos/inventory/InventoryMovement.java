package pe.sie.inventory.pos.inventory;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "inventory_movements")
public class InventoryMovement {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "merchant_id", nullable = false)
    private Long merchantId;
    @Column(name = "product_id", nullable = false)
    private Long productId;
    @Enumerated(EnumType.STRING)
    @Column(name = "movement_type", nullable = false)
    private MovementType movementType;
    /** Cantidad con signo aplicada al stock (+ entrada, - salida). */
    @Column(nullable = false)
    private int quantity;
    @Column(name = "quantity_before", nullable = false)
    private int quantityBefore;
    @Column(name = "quantity_after", nullable = false)
    private int quantityAfter;
    private String reason;
    @Column(name = "reference_type")
    private String referenceType;
    @Column(name = "reference_id")
    private Long referenceId;
    @Column(nullable = false)
    private String username;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    protected InventoryMovement() {}

    public InventoryMovement(Long merchantId, Long productId, MovementType movementType, int quantity,
                             int quantityBefore, int quantityAfter, String reason,
                             String referenceType, Long referenceId, String username) {
        this.merchantId = merchantId;
        this.productId = productId;
        this.movementType = movementType;
        this.quantity = quantity;
        this.quantityBefore = quantityBefore;
        this.quantityAfter = quantityAfter;
        this.reason = reason;
        this.referenceType = referenceType;
        this.referenceId = referenceId;
        this.username = username;
    }

    public Long getId() { return id; }
    public Long getMerchantId() { return merchantId; }
    public Long getProductId() { return productId; }
    public MovementType getMovementType() { return movementType; }
    public int getQuantity() { return quantity; }
    public int getQuantityBefore() { return quantityBefore; }
    public int getQuantityAfter() { return quantityAfter; }
    public String getReason() { return reason; }
    public String getReferenceType() { return referenceType; }
    public Long getReferenceId() { return referenceId; }
    public String getUsername() { return username; }
    public Instant getCreatedAt() { return createdAt; }
}
