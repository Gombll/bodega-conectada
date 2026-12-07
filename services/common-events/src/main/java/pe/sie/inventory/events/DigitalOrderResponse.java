package pe.sie.inventory.events;

import java.math.BigDecimal;

/** Resultado del pedido digital decidido por pos-api con el stock real. */
public record DigitalOrderResponse(String externalOrderId, Long orderId, Status status, BigDecimal total, String reason) {
    public enum Status { CONFIRMED, REJECTED }
}
