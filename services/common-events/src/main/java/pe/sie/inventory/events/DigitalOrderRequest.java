package pe.sie.inventory.events;

import java.util.List;

/** Pedido digital originado en el simulador Rappi. {@code externalOrderId} es la clave de idempotencia. */
public record DigitalOrderRequest(String externalOrderId, Long merchantId, List<Item> items) {
    public record Item(String sku, int quantity) {}
}
