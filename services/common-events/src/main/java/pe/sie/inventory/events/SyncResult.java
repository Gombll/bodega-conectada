package pe.sie.inventory.events;

import java.util.UUID;

/**
 * Callback middleware -> pos-api con el resultado de una sincronización.
 * {@code finalFailure=true} indica que el middleware agotó sus reintentos automáticos.
 */
public record SyncResult(UUID eventId, boolean success, int attempt, String error, boolean finalFailure) {}
