package pe.sie.inventory.pos.security;

import org.springframework.stereotype.Component;
import pe.sie.inventory.pos.common.ApiException;

/**
 * Regla de negocio: "cada comercio solo accede a sus propios datos" (CP11).
 * Los roles globales (ADMIN_GENERAL, OPERADOR_TECNICO, SISTEMA_EXTERNO) pueden elegir comercio;
 * el resto queda fijado al comercio de su token.
 */
@Component
public class MerchantAccessGuard {

    private final CurrentUser currentUser;

    public MerchantAccessGuard(CurrentUser currentUser) {
        this.currentUser = currentUser;
    }

    public boolean isGlobal() {
        return currentUser.hasAnyRole(Roles.ADMIN_GENERAL, Roles.OPERADOR_TECNICO, Roles.SISTEMA_EXTERNO);
    }

    /**
     * Devuelve el comercio efectivo. Para roles globales puede ser null (= todos) si no se indicó.
     */
    public Long resolve(Long requestedMerchantId) {
        if (isGlobal()) {
            return requestedMerchantId;
        }
        Long own = currentUser.merchantId();
        if (own == null) {
            throw ApiException.forbidden("El usuario no está asociado a un comercio");
        }
        if (requestedMerchantId != null && !requestedMerchantId.equals(own)) {
            throw ApiException.forbidden("No tiene acceso a los datos de otro comercio");
        }
        return own;
    }

    /** Igual que {@link #resolve} pero exige un comercio concreto. */
    public Long require(Long requestedMerchantId) {
        Long merchantId = resolve(requestedMerchantId);
        if (merchantId == null) {
            throw ApiException.badRequest("MERCHANT_REQUIRED", "Debe indicar merchantId");
        }
        return merchantId;
    }

    /** Verifica que un recurso ya cargado pertenezca al comercio del usuario. */
    public void check(Long resourceMerchantId) {
        if (isGlobal()) return;
        Long own = currentUser.merchantId();
        if (own == null || !own.equals(resourceMerchantId)) {
            throw ApiException.forbidden("No tiene acceso a los datos de otro comercio");
        }
    }
}
