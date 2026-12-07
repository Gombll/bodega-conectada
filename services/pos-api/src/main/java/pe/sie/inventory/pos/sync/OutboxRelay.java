package pe.sie.inventory.pos.sync;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import pe.sie.inventory.events.EventAck;
import pe.sie.inventory.events.InventoryChangedEvent;

/**
 * Entrega los eventos del outbox al middleware (at-least-once). La llamada HTTP se hace FUERA de
 * transacción; el cambio de estado se guarda después en una transacción corta.
 * Si el middleware no responde, reprograma con backoff exponencial y registra el error (RF13).
 */
@Component
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    private final SyncEventRepository eventRepository;
    private final SyncErrorRepository errorRepository;
    private final OutboxService outboxService;
    private final MiddlewareClient middlewareClient;
    private final TransactionTemplate tx;
    private final RelayProperties props;

    public OutboxRelay(SyncEventRepository eventRepository, SyncErrorRepository errorRepository,
                       OutboxService outboxService, MiddlewareClient middlewareClient, TransactionTemplate tx,
                       RelayProperties props) {
        this.eventRepository = eventRepository;
        this.errorRepository = errorRepository;
        this.outboxService = outboxService;
        this.middlewareClient = middlewareClient;
        this.tx = tx;
        this.props = props;
    }

    /** Procesa un lote. Devuelve cuántos eventos se entregaron. */
    public int runOnce() {
        Instant now = Instant.now();
        List<SyncEvent> due = eventRepository.findDue(now, now.minusSeconds(props.sentTimeoutSeconds()),
                PageRequest.of(0, props.batchSize()));
        int delivered = 0;
        for (SyncEvent event : due) {
            InventoryChangedEvent payload = outboxService.read(event);
            try {
                EventAck ack = middlewareClient.send(payload);
                boolean alreadySynced = ack != null && ack.status() == EventAck.Status.ALREADY_SYNCED;
                tx.executeWithoutResult(s -> onDelivered(event.getId(), alreadySynced));
                delivered++;
                log.info("sync_event entregado id={} type={} created={}", event.getId(), event.getEventType(), event.getCreatedAt());
            } catch (RuntimeException ex) {
                String error = ex.getClass().getSimpleName() + ": " + ex.getMessage();
                tx.executeWithoutResult(s -> onDeliveryFailed(event.getId(), error));
                log.warn("Middleware no disponible; sync_event id={} type={} reprogramado: {}",
                        event.getId(), event.getEventType(), error);
                break; // el middleware está caído: no insistir con el resto del lote
            }
        }
        return delivered;
    }

    private void onDelivered(UUID id, boolean alreadySynced) {
        SyncEvent e = eventRepository.findById(id).orElseThrow();
        Instant now = Instant.now();
        if (alreadySynced) {
            e.markSynced(now);
        } else if (e.getStatus() == SyncStatus.PENDING || e.getStatus() == SyncStatus.SENT) {
            // si el callback llegó antes que esta actualización (SYNCED/RETRYING), no se pisa
            e.markSent(now);
        }
    }

    private void onDeliveryFailed(UUID id, String error) {
        SyncEvent e = eventRepository.findById(id).orElseThrow();
        Instant now = Instant.now();
        long backoff = Math.min(props.maxBackoffSeconds(),
                props.baseBackoffSeconds() * (1L << Math.min(e.getAttempts(), 16)));
        e.markDeliveryFailed(error, now.plus(Duration.ofSeconds(backoff)), now);
        errorRepository.save(new SyncError(id, SyncError.STAGE_DELIVERY, e.getAttempts(), error));
    }
}
