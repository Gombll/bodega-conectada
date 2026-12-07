package pe.sie.inventory.pos.inventory;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;

public final class InventoryDtos {
    private InventoryDtos() {}

    public record InventoryResponse(Long productId, Long merchantId, String sku, String productName,
                                    int quantity, int lowStockThreshold, boolean lowStock, long version,
                                    Instant updatedAt) {
        public static InventoryResponse from(Inventory i) {
            var p = i.getProduct();
            return new InventoryResponse(p.getId(), i.getMerchantId(), p.getSku(), p.getName(), i.getQuantity(),
                    p.getLowStockThreshold(), i.getQuantity() <= p.getLowStockThreshold(), i.getVersion(),
                    i.getUpdatedAt());
        }
    }

    public record MovementRequest(
            @NotNull Long productId,
            @NotNull MovementType type,
            @NotNull @Min(0) Integer quantity,
            @Size(max = 250) String reason) {}

    public record MovementResponse(Long id, Long merchantId, Long productId, MovementType type, int quantity,
                                   int quantityBefore, int quantityAfter, String reason, String referenceType,
                                   Long referenceId, String username, Instant createdAt) {
        public static MovementResponse from(InventoryMovement m) {
            return new MovementResponse(m.getId(), m.getMerchantId(), m.getProductId(), m.getMovementType(),
                    m.getQuantity(), m.getQuantityBefore(), m.getQuantityAfter(), m.getReason(),
                    m.getReferenceType(), m.getReferenceId(), m.getUsername(), m.getCreatedAt());
        }
    }
}
