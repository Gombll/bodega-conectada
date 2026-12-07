package pe.sie.inventory.pos.inventory;

import jakarta.persistence.*;
import java.time.Instant;
import pe.sie.inventory.pos.catalog.Product;

/** Existencias autoritativas de un producto. Solo se modifica a través de {@link InventoryService}. */
@Entity
@Table(name = "inventory")
public class Inventory {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "merchant_id", nullable = false)
    private Long merchantId;
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false, unique = true)
    private Product product;
    @Column(nullable = false)
    private int quantity;
    @Version
    @Column(nullable = false)
    private long version;
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    protected Inventory() {}

    public Inventory(Product product, int quantity) {
        this.product = product;
        this.merchantId = product.getMerchantId();
        this.quantity = quantity;
    }

    void setQuantity(int quantity) {
        this.quantity = quantity;
        this.updatedAt = Instant.now();
    }

    public Long getId() { return id; }
    public Long getMerchantId() { return merchantId; }
    public Product getProduct() { return product; }
    public int getQuantity() { return quantity; }
    public long getVersion() { return version; }
    public Instant getUpdatedAt() { return updatedAt; }
}
