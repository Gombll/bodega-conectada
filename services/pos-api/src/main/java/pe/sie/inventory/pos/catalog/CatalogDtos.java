package pe.sie.inventory.pos.catalog;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;

public final class CatalogDtos {
    private CatalogDtos() {}

    public record CategoryRequest(Long merchantId, @NotBlank @Size(max = 100) String name, Boolean active) {}

    public record CategoryResponse(Long id, Long merchantId, String name, boolean active) {
        public static CategoryResponse from(Category c) {
            return new CategoryResponse(c.getId(), c.getMerchantId(), c.getName(), c.isActive());
        }
    }

    public record CreateProductRequest(
            Long merchantId,
            Long categoryId,
            @NotBlank @Size(max = 60) @Pattern(regexp = "[A-Za-z0-9._-]+", message = "solo letras, números, . _ -") String sku,
            @NotBlank @Size(max = 150) String name,
            @Size(max = 500) String description,
            @NotNull @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal price,
            @Min(0) Integer lowStockThreshold,
            @Min(0) Integer initialStock) {}

    public record UpdateProductRequest(
            Long categoryId,
            @NotBlank @Size(max = 150) String name,
            @Size(max = 500) String description,
            @NotNull @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal price,
            @NotNull @Min(0) Integer lowStockThreshold,
            Boolean active) {}

    public record ProductResponse(Long id, Long merchantId, Long categoryId, String categoryName, String sku,
                                  String name, String description, BigDecimal price, String currency,
                                  int lowStockThreshold, boolean active, Integer stock,
                                  Instant createdAt, Instant updatedAt) {
        public static ProductResponse from(Product p, Integer stock) {
            Category c = p.getCategory();
            return new ProductResponse(p.getId(), p.getMerchantId(), c != null ? c.getId() : null,
                    c != null ? c.getName() : null, p.getSku(), p.getName(), p.getDescription(), p.getPrice(),
                    "PEN", p.getLowStockThreshold(), p.isActive(), stock, p.getCreatedAt(), p.getUpdatedAt());
        }
    }
}
