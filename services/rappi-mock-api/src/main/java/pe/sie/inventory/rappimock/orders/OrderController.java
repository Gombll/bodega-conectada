package pe.sie.inventory.rappimock.orders;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import pe.sie.inventory.events.DigitalOrderRequest;
import pe.sie.inventory.events.DigitalOrderResponse;
import pe.sie.inventory.rappimock.catalog.CatalogItemRepository;
import tools.jackson.databind.ObjectMapper;

/**
 * Escenario B desde el lado del cliente: el pedido se valida contra el catálogo visible y luego
 * el POS (vía middleware) lo confirma o rechaza con el stock REAL.
 */
@RestController
@RequestMapping("/mock/orders")
@Tag(name = "Pedidos (cliente simulado)")
public class OrderController {

    private static final Logger log = LoggerFactory.getLogger(OrderController.class);

    public record OrderItem(String sku, int quantity) {}
    public record CreateOrderRequest(Long merchantId, List<OrderItem> items) {}
    public record OrderView(String externalOrderId, Long merchantId, MockOrder.Status status, BigDecimal total,
                            String currency, Long posOrderId, String reason, String items, Instant createdAt) {
        static OrderView from(MockOrder o) {
            return new OrderView(o.getExternalOrderId(), o.getMerchantId(), o.getStatus(), o.getTotal(), "PEN",
                    o.getPosOrderId(), o.getReason(), o.getItems(), o.getCreatedAt());
        }
    }

    private final MockOrderRepository repository;
    private final CatalogItemRepository catalog;
    private final MiddlewareClient middleware;
    private final ObjectMapper objectMapper;

    public OrderController(MockOrderRepository repository, CatalogItemRepository catalog, MiddlewareClient middleware,
                           ObjectMapper objectMapper) {
        this.repository = repository;
        this.catalog = catalog;
        this.middleware = middleware;
        this.objectMapper = objectMapper;
    }

    @PostMapping
    @Operation(summary = "Realizar un pedido como cliente")
    public ResponseEntity<OrderView> create(@RequestBody CreateOrderRequest request) {
        if (request == null || request.merchantId() == null || request.items() == null || request.items().isEmpty()) {
            throw new IllegalArgumentException("merchantId e items son obligatorios");
        }
        for (OrderItem i : request.items()) {
            if (i == null || i.sku() == null || i.sku().isBlank() || i.quantity() <= 0) {
                throw new IllegalArgumentException("Ítem inválido: sku obligatorio y cantidad mayor que 0");
            }
        }
        MockOrder order = repository.save(new MockOrder("RP-" + UUID.randomUUID(), request.merchantId(),
                objectMapper.writeValueAsString(request.items())));

        // 1) disponibilidad según el catálogo visible
        List<String> unavailable = new ArrayList<>();
        for (OrderItem i : request.items()) {
            var item = catalog.findByMerchantIdAndSku(request.merchantId(), i.sku()).orElse(null);
            if (item == null || !item.isActive() || item.getStock() < i.quantity()) unavailable.add(i.sku());
        }
        if (!unavailable.isEmpty()) {
            order.resolve(MockOrder.Status.REJECTED, null, null, "No disponible en el catálogo: " + unavailable);
            return ResponseEntity.status(HttpStatus.CREATED).body(OrderView.from(repository.save(order)));
        }
        // 2) el POS decide con el stock real
        return ResponseEntity.status(HttpStatus.CREATED).body(OrderView.from(sendToPos(order, request)));
    }

    @PostMapping("/{externalOrderId}/retry")
    @Operation(summary = "Reintentar un pedido que quedó en ERROR (mismo externalOrderId: idempotente)")
    public OrderView retry(@PathVariable String externalOrderId) {
        MockOrder order = load(externalOrderId);
        if (order.getStatus() != MockOrder.Status.ERROR) return OrderView.from(order);
        List<OrderItem> items = List.of(objectMapper.readValue(order.getItems(), OrderItem[].class));
        return OrderView.from(sendToPos(order, new CreateOrderRequest(order.getMerchantId(), items)));
    }

    @GetMapping("/{externalOrderId}")
    public OrderView get(@PathVariable String externalOrderId) {
        return OrderView.from(load(externalOrderId));
    }

    private MockOrder sendToPos(MockOrder order, CreateOrderRequest request) {
        var dto = new DigitalOrderRequest(order.getExternalOrderId(), request.merchantId(),
                request.items().stream().map(i -> new DigitalOrderRequest.Item(i.sku(), i.quantity())).toList());
        try {
            DigitalOrderResponse r = middleware.sendOrder(dto);
            order.resolve(r.status() == DigitalOrderResponse.Status.CONFIRMED ? MockOrder.Status.CONFIRMED
                    : MockOrder.Status.REJECTED, r.total(), r.orderId(), r.reason());
        } catch (RuntimeException ex) {
            log.warn("No se pudo enviar el pedido {}: {}", order.getExternalOrderId(), ex.getMessage());
            order.resolve(MockOrder.Status.ERROR, null, null, "Middleware/POS no disponible; puede reintentar");
        }
        return repository.save(order);
    }

    private MockOrder load(String id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Pedido no encontrado"));
    }
}
