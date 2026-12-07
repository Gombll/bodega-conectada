package pe.sie.inventory.pos.sync;

import java.time.Instant;
import java.util.EnumSet;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.sie.inventory.events.SyncResult;
import pe.sie.inventory.pos.audit.AuditService;
import pe.sie.inventory.pos.common.ApiException;

@Service
public class SyncService {

    private static final Logger log = LoggerFactory.getLogger(SyncService.class);

    private final SyncEventRepository eventRepository;
    private final SyncErrorRepository errorRepository;
    private final AuditService audit;

    public SyncService(SyncEventRepository eventRepository, SyncErrorRepository errorRepository, AuditService audit) {
        this.eventRepository = eventRepository;
        this.errorRepository = errorRepository;
        this.audit = audit;
    }

    /** Callback del middleware con el resultado de aplicar el evento en Rappi. */
    @Transactional
    public void handleResult(UUID id, SyncResult result) {
        SyncEvent event = eventRepository.findById(id).orElseThrow(() -> ApiException.notFound("Evento", id));
        Instant now = Instant.now();
        if (event.getStatus() == SyncStatus.SYNCED) {
            return; // callback duplicado: idempotente
        }
        if (result.success()) {
            event.markSynced(now);
            log.info("sync_event sincronizado id={} type={} created={}", id, event.getEventType(), event.getCreatedAt());
        } else {
            errorRepository.save(new SyncError(id, SyncError.STAGE_TARGET, result.attempt(), result.error()));
            if (result.finalFailure()) {
                event.markFailed(result.error(), now);
                log.error("sync_event FALLIDO id={} type={} created={} (reintentos agotados)",
                        id, event.getEventType(), event.getCreatedAt());
            } else {
                event.markRetrying(result.error(), now);
            }
        }
    }

    /** RF14: reintento manual. Vuelve a poner el evento en el outbox. */
    @Transactional
    public SyncEvent retry(SyncEvent event) {
        if (!EnumSet.of(SyncStatus.FAILED, SyncStatus.RETRYING, SyncStatus.PENDING, SyncStatus.SENT)
                .contains(event.getStatus())) {
            throw ApiException.conflict("ALREADY_SYNCED", "El evento ya está sincronizado");
        }
        event.requeue(Instant.now());
        audit.log(event.getMerchantId(), "SYNC_RETRY", "sync_event", event.getId(), "sku=" + event.getSku());
        return eventRepository.save(event);
    }
}
