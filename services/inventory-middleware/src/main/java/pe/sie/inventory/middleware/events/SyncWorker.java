package pe.sie.inventory.middleware.events;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClientResponseException;
import pe.sie.inventory.events.CatalogItemUpdate;
import pe.sie.inventory.events.InventoryChangedEvent;
import pe.sie.inventory.events.SyncResult;
import pe.sie.inventory.middleware.clients.PosApiClient;
import pe.sie.inventory.middleware.clients.RappiClient;
import pe.sie.inventory.middleware.config.WorkerProperties;

/**
 * Aplica los eventos pendientes en el simulador Rappi, con reintentos y backoff exponencial (RF14),
 * y notifica cada resultado a pos-api (RF13). Las llamadas HTTP se hacen fuera de transacción.
 */
@Component
public class SyncWorker {

    private static final Logger log = LoggerFactory.getLogger(SyncWorker.class);

    private final InboundEventRepository repository;
    private final EventIngestService ingestService;
    private final RappiClient rappiClient;
    private final PosApiClient posApiClient;
    private final TransactionTemplate tx;
    private final WorkerProperties props;

    public SyncWorker(InboundEventRepository repository, EventIngestService ingestService, RappiClient rappiClient,
                      PosApiClient posApiClient, TransactionTemplate tx, WorkerProperties props) {
        this.repository = repository;
        this.ingestService = ingestService;
        this.rappiClient = rappiClient;
        this.posApiClient = posApiClient;
        this.tx = tx;
        this.props = props;
    }

    public void runOnce() {
        runOnce(Instant.now());
    }

    /** {@code now} es parámetro para poder simular el paso del tiempo en pruebas. */
    public void runOnce(Instant now) {
        for (InboundEvent e : repository.findDue(now, PageRequest.of(0, props.batchSize()))) {
            InventoryChangedEvent event = ingestService.read(e);
            try {
                rappiClient.upsertCatalogItem(event.merchantId(), event.sku(), new CatalogItemUpdate(
                        event.productName(), event.price(), event.quantity(), event.active(), event.stockVersion()));
                tx.executeWithoutResult(s -> repository.findById(e.getEventId()).orElseThrow().succeeded(Instant.now()));
                log.info("Rappi actualizado id={} type={} created={}", event.eventId(), event.eventType(), event.occurredAt());
            } catch (RuntimeException ex) {
                String error = describe(ex);
                tx.executeWithoutResult(s -> {
                    InboundEvent current = repository.findById(e.getEventId()).orElseThrow();
                    boolean dead = current.getAttempts() + 1 >= props.maxAttempts();
                    long backoff = Math.min(props.maxBackoffSeconds(),
                            props.baseBackoffSeconds() * (1L << Math.min(current.getAttempts(), 16)));
                    current.failed(error, now.plus(Duration.ofSeconds(backoff)), dead, Instant.now());
                });
                log.warn("Fallo al actualizar Rappi id={} type={}: {}", event.eventId(), event.eventType(), error);
            }
        }
        flushAcks();
    }

    /** Notifica a pos-api los resultados pendientes; si pos-api está caído se reintenta en el próximo ciclo. */
    void flushAcks() {
        for (InboundEvent e : repository.findByAckPendingTrueOrderByUpdatedAtAsc(PageRequest.of(0, props.batchSize()))) {
            SyncResult result = switch (e.getStatus()) {
                case SUCCEEDED -> new SyncResult(e.getEventId(), true, e.getAttempts(), null, false);
                case DEAD -> new SyncResult(e.getEventId(), false, e.getAttempts(), e.getLastError(), true);
                default -> new SyncResult(e.getEventId(), false, e.getAttempts(), e.getLastError(), false);
            };
            try {
                posApiClient.reportResult(result);
                UUID id = e.getEventId();
                tx.executeWithoutResult(s -> repository.findById(id).orElseThrow().acked());
            } catch (RuntimeException ex) {
                log.warn("No se pudo notificar a pos-api el resultado de {}: {}", e.getEventId(), describe(ex));
                return;
            }
        }
    }

    private static String describe(RuntimeException ex) {
        if (ex instanceof RestClientResponseException r) {
            return "HTTP " + r.getStatusCode().value() + " " + r.getStatusText();
        }
        return ex.getClass().getSimpleName() + ": " + ex.getMessage();
    }
}
