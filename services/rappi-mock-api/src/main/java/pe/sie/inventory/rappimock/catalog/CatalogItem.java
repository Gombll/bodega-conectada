package pe.sie.inventory.rappimock.catalog;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "catalog_items")
public class CatalogItem {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "merchant_id", nullable = false)
    private Long merchantId;
    @Column(nullable = false)
    private String sku;
    @Column(nullable = false)
    private String name;
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal price;
    @Column(nullable = false)
    private int stock;
    @Column(nullable = false)
    private boolean active;
    @Column(name = "stock_version", nullable = false)
    private long stockVersion;
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    protected CatalogItem() {}

    public CatalogItem(Long merchantId, String sku) {
        this.merchantId = merchantId;
        this.sku = sku;
        this.stockVersion = -1;
    }

    public void apply(String name, BigDecimal price, int stock, boolean active, long stockVersion) {
        this.name = name;
        this.price = price;
        this.stock = stock;
        this.active = active;
        this.stockVersion = stockVersion;
        this.updatedAt = Instant.now();
    }

    public Long getId() { return id; }
    public Long getMerchantId() { return merchantId; }
    public String getSku() { return sku; }
    public String getName() { return name; }
    public BigDecimal getPrice() { return price; }
    public int getStock() { return stock; }
    public boolean isActive() { return active; }
    public long getStockVersion() { return stockVersion; }
    public Instant getUpdatedAt() { return updatedAt; }
}
