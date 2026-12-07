package pe.sie.inventory.pos.sync;

public enum SyncStatus {
    /** En el outbox, aún no entregado al middleware (o reprogramado por fallo de entrega). */
    PENDING,
    /** Entregado al middleware; esperando el resultado. */
    SENT,
    /** El middleware informó un fallo y lo está reintentando. */
    RETRYING,
    /** Confirmado por el simulador Rappi. */
    SYNCED,
    /** Reintentos automáticos agotados: requiere reintento manual (RF14). */
    FAILED
}
