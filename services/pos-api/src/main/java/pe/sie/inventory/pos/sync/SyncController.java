package pe.sie.inventory.pos.sync;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import pe.sie.inventory.pos.common.ApiException;
import pe.sie.inventory.pos.common.PageResponse;
import pe.sie.inventory.pos.security.MerchantAccessGuard;

@RestController
@RequestMapping("/api/sync")
@PreAuthorize("hasAnyRole('ADMIN_GENERAL','OPERADOR_TECNICO','ADMIN_COMERCIO')")
@Tag(name = "Sincronización", description = "RF10, RF13, RF14: eventos, errores y reintentos")
public class SyncController {

    public record SyncEventResponse(UUID id, Long merchantId, String eventType, String sku, SyncStatus status,
                                    int attempts, Instant nextAttemptAt, String lastError, Instant createdAt,
                                    Instant updatedAt, Instant syncedAt) {
        static SyncEventResponse from(SyncEvent e) {
            return new SyncEventResponse(e.getId(), e.getMerchantId(), e.getEventType(), e.getSku(), e.getStatus(),
                    e.getAttempts(), e.getNextAttemptAt(), e.getLastError(), e.getCreatedAt(), e.getUpdatedAt(),
                    e.getSyncedAt());
        }
    }

    public record SyncErrorResponse(Long id, String stage, int attempt, String message, Instant createdAt) {}

    public record SyncEventDetail(SyncEventResponse event, List<SyncErrorResponse> errors) {}

    private final SyncEventRepository eventRepository;
    private final SyncErrorRepository errorRepository;
    private final SyncService syncService;
    private final MerchantAccessGuard guard;

    public SyncController(SyncEventRepository eventRepository, SyncErrorRepository errorRepository,
                          SyncService syncService, MerchantAccessGuard guard) {
        this.eventRepository = eventRepository;
        this.errorRepository = errorRepository;
        this.syncService = syncService;
        this.guard = guard;
    }

    @GetMapping("/events")
    @Operation(summary = "Consultar sincronizaciones")
    @Transactional(readOnly = true)
    public PageResponse<SyncEventResponse> list(@RequestParam(required = false) Long merchantId,
                                                @RequestParam(required = false) SyncStatus status,
                                                @RequestParam(defaultValue = "0") int page,
                                                @RequestParam(defaultValue = "50") int size) {
        var result = eventRepository.search(guard.resolve(merchantId), status,
                PageRequest.of(page, Math.min(size, 200), Sort.by(Sort.Direction.DESC, "createdAt")));
        return PageResponse.of(result, SyncEventResponse::from);
    }

    @GetMapping("/events/{id}")
    @Transactional(readOnly = true)
    public SyncEventDetail get(@PathVariable UUID id) {
        SyncEvent e = load(id);
        var errors = errorRepository.findBySyncEventIdOrderByCreatedAtAsc(id).stream()
                .map(x -> new SyncErrorResponse(x.getId(), x.getStage(), x.getAttempt(), x.getMessage(), x.getCreatedAt()))
                .toList();
        return new SyncEventDetail(SyncEventResponse.from(e), errors);
    }

    @PostMapping("/retry/{id}")
    @Operation(summary = "Reintentar una sincronización pendiente o fallida")
    public SyncEventResponse retry(@PathVariable UUID id) {
        return SyncEventResponse.from(syncService.retry(load(id)));
    }

    private SyncEvent load(UUID id) {
        SyncEvent e = eventRepository.findById(id).orElseThrow(() -> ApiException.notFound("Evento", id));
        guard.check(e.getMerchantId());
        return e;
    }
}
