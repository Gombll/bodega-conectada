package pe.sie.inventory.pos.sales;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class SaleDtos {
    private SaleDtos() {}

    public record SaleItemRequest(@NotNull Long productId, @NotNull @Min(1) @Max(10000) Integer quantity) {}

    public record CreateSaleRequest(Long merchantId, @NotEmpty @Size(max = 100) List<@Valid SaleItemRequest> items) {}

    public record SaleDetailResponse(Long productId, int quantity, BigDecimal unitPrice, BigDecimal subtotal) {}

    public record SaleResponse(Long id, Long merchantId, Long sellerId, String clientRequestId, BigDecimal total,
                               String currency, Instant createdAt, List<SaleDetailResponse> details) {
        public static SaleResponse from(Sale s) {
            return new SaleResponse(s.getId(), s.getMerchantId(), s.getSellerId(), s.getClientRequestId(),
                    s.getTotal(), s.getCurrency(), s.getCreatedAt(),
                    s.getDetails().stream().map(d -> new SaleDetailResponse(d.getProductId(), d.getQuantity(),
                            d.getUnitPrice(), d.getSubtotal())).toList());
        }
    }
}
