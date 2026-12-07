package pe.sie.inventory.middleware.events;

import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.sie.inventory.events.EventAck;
import pe.sie.inventory.events.InventoryChangedEvent;
import tools.jackson.databind.ObjectMapper;

/**
 * Recepción con deduplicación por eventId (CP08): un evento ya aplicado no se vuelve a aplicar;
 * uno pendiente o fallido se reprograma de inmediato (reintento manual desde pos-api).
 */
@Service
public class EventIngestService {

    private static final Logger log = LoggerFactory.getLogger(EventIngestService.class);

    private final InboundEventRepository repository;
    private final ObjectMapper objectMapper;

    public EventIngestService(InboundEventRepository repository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public EventAck receive(InventoryChangedEvent event) {
        validate(event);
        Instant now = Instant.now();
        var existing = repository.findById(event.eventId());
        if (existing.isPresent()) {
            InboundEvent e = existing.get();
            if (e.getStatus() == InboundStatus.SUCCEEDED) {
                log.info("Evento duplicado ya sincronizado id={} type={}", e.getEventId(), e.getEventType());
                return new EventAck(e.getEventId(), EventAck.Status.ALREADY_SYNCED);
            }
            e.reschedule(now);
            log.info("Evento reenviado, se reprograma id={} type={}", e.getEventId(), e.getEventType());
            return new EventAck(e.getEventId(), EventAck.Status.ACCEPTED);
        }
        repository.save(new InboundEvent(event.eventId(), event.merchantId(), event.sku(), event.eventType(),
                event.stockVersion(), objectMapper.writeValueAsString(event), now));
        log.info("Evento recibido id={} type={} created={}", event.eventId(), event.eventType(), event.occurredAt());
        return new EventAck(event.eventId(), EventAck.Status.ACCEPTED);
    }

    public InventoryChangedEvent read(InboundEvent e) {
        return objectMapper.readValue(e.getPayload(), InventoryChangedEvent.class);
    }

    private static void validate(InventoryChangedEvent e) {
        if (e == null || e.eventId() == null) throw new IllegalArgumentException("eventId es obligatorio");
        if (e.merchantId() == null) throw new IllegalArgumentException("merchantId es obligatorio");
        if (e.sku() == null || e.sku().isBlank() || e.sku().length() > 60) throw new IllegalArgumentException("sku inválido");
        if (e.quantity() < 0) throw new IllegalArgumentException("quantity no puede ser negativa");
        if (e.price() == null || e.price().signum() < 0) throw new IllegalArgumentException("price inválido");
        if (e.eventType() == null) throw new IllegalArgumentException("eventType es obligatorio");
    }
}
