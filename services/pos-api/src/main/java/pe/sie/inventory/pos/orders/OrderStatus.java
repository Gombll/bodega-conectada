package pe.sie.inventory.pos.orders;

/** PENDING solo existe dentro de la transacción de registro; se persiste CONFIRMED o REJECTED. */
public enum OrderStatus { PENDING, CONFIRMED, REJECTED }
