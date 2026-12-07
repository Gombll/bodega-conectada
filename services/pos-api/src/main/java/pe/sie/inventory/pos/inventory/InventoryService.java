package pe.sie.inventory.pos.inventory;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.sie.inventory.events.InventoryChangedEvent;
import pe.sie.inventory.pos.audit.AuditService;
import pe.sie.inventory.pos.catalog.Product;
import pe.sie.inventory.pos.common.ApiException;
import pe.sie.inventory.pos.security.CurrentUser;
import pe.sie.inventory.pos.sync.OutboxService;

/**
 * ÚNICO punto de escritura del stock. Cada cambio:
 * bloquea la fila (FOR UPDATE), valida que no quede negativo, registra el movimiento,
 * audita y deja el evento de sincronización en el outbox, todo en una transacción.
 */
@Service
public class InventoryService {

    private static final Logger log = LoggerFactory.getLogger(InventoryService.class);

    private final InventoryRepository inventoryRepository;
    private final InventoryMovementRepository movementRepository;
    private final OutboxService outboxService;
    private final AuditService auditService;
    private final CurrentUser currentUser;

    public InventoryService(InventoryRepository inventoryRepository, InventoryMovementRepository movementRepository,
                            OutboxService outboxService, AuditService auditService, CurrentUser currentUser) {
        this.inventoryRepository = inventoryRepository;
        this.movementRepository = movementRepository;
        this.outboxService = outboxService;
        this.auditService = auditService;
        this.currentUser = currentUser;
    }

    /** Crea el registro de existencias de un producto nuevo (stock 0). */
    @Transactional
    public Inventory createFor(Product product) {
        return inventoryRepository.saveAndFlush(new Inventory(product, 0));
    }

    /**
     * Aplica un movimiento. Para IN/OUT {@code quantity} es la cantidad (&gt; 0);
     * para ADJUSTMENT es la nueva cantidad absoluta (&gt;= 0).
     */
    @Transactional
    public InventoryMovement apply(Long productId, MovementType type, int quantity, String reason,
                                   String referenceType, Long referenceId) {
        if (type == MovementType.ADJUSTMENT ? quantity < 0 : quantity <= 0) {
            throw ApiException.badRequest("INVALID_QUANTITY", "Cantidad inválida para " + type);
        }
        Inventory inventory = inventoryRepository.lockByProductId(productId)
                .orElseThrow(() -> ApiException.notFound("Inventario del producto", productId));
        Product product = inventory.getProduct();

        int before = inventory.getQuantity();
        int after = switch (type) {
            case IN -> before + quantity;
            case OUT -> before - quantity;
            case ADJUSTMENT -> quantity;
        };
        if (after < 0) {
            throw ApiException.unprocessable("INSUFFICIENT_STOCK",
                    "Stock insuficiente para " + product.getSku() + ": disponible " + before + ", solicitado " + quantity);
        }

        inventory.setQuantity(after);
        inventoryRepository.saveAndFlush(inventory); // incrementa version: se usa como stockVersion del evento

        InventoryMovement movement = movementRepository.save(new InventoryMovement(
                inventory.getMerchantId(), productId, type, after - before, before, after,
                reason, referenceType, referenceId, currentUser.username()));

        auditService.log(inventory.getMerchantId(), "STOCK_" + type, "inventory", productId,
                "sku=" + product.getSku() + " " + before + "->" + after
                        + (referenceType != null ? " ref=" + referenceType + ":" + referenceId : ""));

        outboxService.enqueue(InventoryChangedEvent.STOCK_CHANGED, inventory);

        if (after <= product.getLowStockThreshold() && before > product.getLowStockThreshold()) {
            log.warn("Stock bajo: merchant={} sku={} cantidad={} umbral={}",
                    inventory.getMerchantId(), product.getSku(), after, product.getLowStockThreshold());
        }
        return movement;
    }
}
