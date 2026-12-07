package pe.sie.inventory.pos.orders;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import pe.sie.inventory.events.DigitalOrderRequest;
import pe.sie.inventory.events.DigitalOrderResponse;
import pe.sie.inventory.pos.common.ApiException;
import pe.sie.inventory.pos.common.PageResponse;
import pe.sie.inventory.pos.security.MerchantAccessGuard;

@RestController
@RequestMapping("/api/orders")
@Tag(name = "Pedidos digitales", description = "RF08: pedidos recibidos desde Rappi vía middleware")
public class OrderController {

    public record OrderDetailResponse(Long productId, String sku, int quantity, BigDecimal unitPrice, BigDecimal subtotal) {}

    public record OrderResponse(Long id, Long merchantId, String externalOrderId, String channel, OrderStatus status,
                                BigDecimal total, String currency, String rejectReason, Instant createdAt,
                                List<OrderDetailResponse> details) {
        static OrderResponse from(CustomerOrder o) {
            return new OrderResponse(o.getId(), o.getMerchantId(), o.getExternalOrderId(), o.getChannel(),
                    o.getStatus(), o.getTotal(), o.getCurrency(), o.getRejectReason(), o.getCreatedAt(),
                    o.getDetails().stream().map(d -> new OrderDetailResponse(d.getProductId(), d.getSku(),
                            d.getQuantity(), d.getUnitPrice(), d.getSubtotal())).toList());
        }
    }

    private final OrderService orderService;
    private final OrderRepository orderRepository;
    private final MerchantAccessGuard guard;

    public OrderController(OrderService orderService, OrderRepository orderRepository, MerchantAccessGuard guard) {
        this.orderService = orderService;
        this.orderRepository = orderRepository;
        this.guard = guard;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('SISTEMA_EXTERNO','ADMIN_GENERAL')")
    @Operation(summary = "Registrar pedido digital",
            description = "Confirma o rechaza según el stock real. Reenviar el mismo externalOrderId devuelve el resultado original (200).")
    public ResponseEntity<DigitalOrderResponse> create(
            @RequestHeader(value = "Idempotency-Key", required = false) String key,
            @RequestBody DigitalOrderRequest request) {
        if (key != null && request != null && !key.equals(request.externalOrderId())) {
            throw ApiException.badRequest("IDEMPOTENCY_KEY_MISMATCH", "Idempotency-Key debe coincidir con externalOrderId");
        }
        var result = orderService.register(request);
        return ResponseEntity.status(result.replayed() ? HttpStatus.OK : HttpStatus.CREATED)
                .body(OrderService.toResponse(result.order()));
    }

    @GetMapping
    @Transactional(readOnly = true)
    public PageResponse<OrderResponse> list(@RequestParam(required = false) Long merchantId,
                                            @RequestParam(defaultValue = "0") int page,
                                            @RequestParam(defaultValue = "50") int size) {
        var result = orderRepository.search(guard.resolve(merchantId),
                PageRequest.of(page, Math.min(size, 200), Sort.by(Sort.Direction.DESC, "id")));
        return PageResponse.of(result, OrderResponse::from);
    }

    @GetMapping("/{id}")
    @Transactional(readOnly = true)
    public OrderResponse get(@PathVariable Long id) {
        CustomerOrder o = orderRepository.findById(id).orElseThrow(() -> ApiException.notFound("Pedido", id));
        guard.check(o.getMerchantId());
        return OrderResponse.from(o);
    }
}
