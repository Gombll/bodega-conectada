package pe.sie.inventory.middleware;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import pe.sie.inventory.events.DigitalOrderRequest;
import pe.sie.inventory.events.DigitalOrderResponse;
import pe.sie.inventory.events.EventAck;
import pe.sie.inventory.events.InventoryChangedEvent;
import pe.sie.inventory.middleware.events.EventIngestService;
import pe.sie.inventory.middleware.events.InboundEventRepository;
import pe.sie.inventory.middleware.events.InboundStatus;
import pe.sie.inventory.middleware.orders.OrderForwardService;

@RestController
@RequestMapping("/integration")
@Tag(name = "Integración", description = "Eventos de inventario (POS -> Rappi) y pedidos digitales (Rappi -> POS)")
public class IntegrationController {

    public record InboundEventView(UUID eventId, Long merchantId, String sku, String eventType, long stockVersion,
                                   InboundStatus status, int attempts, Instant nextAttemptAt, String lastError,
                                   boolean ackPending, Instant createdAt, Instant updatedAt) {}

    private final EventIngestService ingestService;
    private final OrderForwardService orderForwardService;
    private final InboundEventRepository repository;

    public IntegrationController(EventIngestService ingestService, OrderForwardService orderForwardService,
                                 InboundEventRepository repository) {
        this.ingestService = ingestService;
        this.orderForwardService = orderForwardService;
        this.repository = repository;
    }

    @PostMapping("/events")
    @Operation(summary = "Recibir un evento de inventario del outbox de pos-api")
    public ResponseEntity<EventAck> receive(@RequestBody InventoryChangedEvent event) {
        EventAck ack = ingestService.receive(event);
        return ResponseEntity.status(ack.status() == EventAck.Status.ACCEPTED ? HttpStatus.ACCEPTED : HttpStatus.OK)
                .body(ack);
    }

    @PostMapping("/orders")
    @Operation(summary = "Recibir un pedido digital de Rappi y reenviarlo a pos-api")
    public DigitalOrderResponse order(@RequestHeader(value = "Idempotency-Key", required = false) String key,
                                      @RequestBody DigitalOrderRequest request) {
        return orderForwardService.forward(key, request);
    }

    @GetMapping("/monitor/events")
    @Operation(summary = "Estado de la bandeja de entrada (operador técnico)")
    public List<InboundEventView> monitor(@RequestParam(required = false) InboundStatus status,
                                          @RequestParam(defaultValue = "50") int size) {
        return repository.search(status, PageRequest.of(0, Math.min(size, 200), Sort.by(Sort.Direction.DESC, "createdAt")))
                .map(e -> new InboundEventView(e.getEventId(), e.getMerchantId(), e.getSku(), e.getEventType(),
                        e.getStockVersion(), e.getStatus(), e.getAttempts(), e.getNextAttemptAt(), e.getLastError(),
                        e.isAckPending(), e.getCreatedAt(), e.getUpdatedAt()))
                .getContent();
    }
}
