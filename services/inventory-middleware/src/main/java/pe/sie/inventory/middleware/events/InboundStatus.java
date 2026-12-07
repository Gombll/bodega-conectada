package pe.sie.inventory.middleware.events;

public enum InboundStatus {
    /** Recibido, pendiente de aplicar en Rappi. */
    PENDING,
    /** Falló el último intento; hay un reintento programado. */
    FAILED,
    /** Aplicado en Rappi (o descartado por versión antigua). */
    SUCCEEDED,
    /** Reintentos agotados; espera reintento manual desde pos-api. */
    DEAD
}
