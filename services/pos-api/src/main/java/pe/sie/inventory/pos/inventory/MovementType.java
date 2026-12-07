package pe.sie.inventory.pos.inventory;

public enum MovementType {
    /** Entrada (compra, reposición, stock inicial). */
    IN,
    /** Salida (venta presencial, pedido digital, merma). */
    OUT,
    /** Ajuste por conteo físico: fija la cantidad. */
    ADJUSTMENT
}
