package pe.sie.inventory.events;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Evento emitido por pos-api (outbox) cada vez que cambia el stock o los datos de un producto.
 * Lleva el estado ABSOLUTO del producto (no un delta): reenviarlo es seguro (idempotente).
 * {@code stockVersion} crece en cada cambio; el destino descarta versiones más antiguas
 * para que una entrega fuera de orden no restaure un stock viejo.
 */
public record InventoryChangedEvent(
        UUID eventId,
        String eventType,
        Instant occurredAt,
        Long merchantId,
        String sku,
        String productName,
        BigDecimal price,
        int quantity,
        boolean active,
        long stockVersion) {

    public static final String PRODUCT_UPSERTED = "PRODUCT_UPSERTED";
    public static final String STOCK_CHANGED = "STOCK_CHANGED";
}
