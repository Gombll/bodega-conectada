package pe.sie.inventory.pos.audit;

import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import pe.sie.inventory.pos.common.PageResponse;
import pe.sie.inventory.pos.security.MerchantAccessGuard;

@RestController
@RequestMapping("/api/audit-logs")
@PreAuthorize("hasAnyRole('ADMIN_GENERAL','OPERADOR_TECNICO','ADMIN_COMERCIO')")
@Tag(name = "Auditoría", description = "RF16")
public class AuditController {

    public record AuditLogResponse(Long id, Long merchantId, String username, String action, String entity,
                                   String entityId, String details, Instant createdAt) {
        static AuditLogResponse from(AuditLog a) {
            return new AuditLogResponse(a.getId(), a.getMerchantId(), a.getUsername(), a.getAction(), a.getEntity(),
                    a.getEntityId(), a.getDetails(), a.getCreatedAt());
        }
    }

    private final AuditLogRepository repository;
    private final MerchantAccessGuard guard;

    public AuditController(AuditLogRepository repository, MerchantAccessGuard guard) {
        this.repository = repository;
        this.guard = guard;
    }

    @GetMapping
    public PageResponse<AuditLogResponse> list(@RequestParam(required = false) Long merchantId,
                                               @RequestParam(required = false) String entity,
                                               @RequestParam(defaultValue = "0") int page,
                                               @RequestParam(defaultValue = "50") int size) {
        var result = repository.search(guard.resolve(merchantId), entity,
                PageRequest.of(page, Math.min(size, 200), Sort.by(Sort.Direction.DESC, "id")));
        return PageResponse.of(result, AuditLogResponse::from);
    }
}
