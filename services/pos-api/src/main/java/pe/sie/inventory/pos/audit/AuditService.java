package pe.sie.inventory.pos.audit;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import pe.sie.inventory.pos.security.CurrentUser;

/** Auditoría de operaciones (RF16). Se ejecuta dentro de la transacción del llamador. */
@Service
public class AuditService {

    private final AuditLogRepository repository;
    private final CurrentUser currentUser;

    public AuditService(AuditLogRepository repository, CurrentUser currentUser) {
        this.repository = repository;
        this.currentUser = currentUser;
    }

    @Transactional
    public void log(Long merchantId, String action, String entity, Object entityId, String details) {
        repository.save(new AuditLog(merchantId, currentUser.username(), action, entity,
                entityId == null ? null : entityId.toString(), details));
    }

    /** Para eventos sin usuario autenticado (p. ej. login fallido); se guarda aunque falle el llamador. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void logAs(String username, Long merchantId, String action, String entity, Object entityId, String details) {
        repository.save(new AuditLog(merchantId, username, action, entity,
                entityId == null ? null : entityId.toString(), details));
    }
}
