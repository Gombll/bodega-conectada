package pe.sie.inventory.pos.catalog;

import jakarta.persistence.*;

@Entity
@Table(name = "categories")
public class Category {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "merchant_id", nullable = false)
    private Long merchantId;
    @Column(nullable = false)
    private String name;
    @Column(nullable = false)
    private boolean active = true;

    protected Category() {}

    public Category(Long merchantId, String name) {
        this.merchantId = merchantId;
        this.name = name;
    }

    public Long getId() { return id; }
    public Long getMerchantId() { return merchantId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
}
