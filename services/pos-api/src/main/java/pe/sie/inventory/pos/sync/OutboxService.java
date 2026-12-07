package pe.sie.inventory.pos.sync;

import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import pe.sie.inventory.events.InventoryChangedEvent;
import pe.sie.inventory.pos.catalog.Product;
import pe.sie.inventory.pos.inventory.Inventory;
import tools.jackson.databind.ObjectMapper;

/**
 * Outbox transaccional: el evento se inserta en la MISMA transacción que el cambio de stock.
 * Si la venta se confirma, el evento existe; si la API externa está caída, la venta no se pierde (RNF10).
 */
@Service
public class OutboxService {

    private final SyncEventRepository repository;
    private final ObjectMapper objectMapper;

    public OutboxService(SyncEventRepository repository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public SyncEvent enqueue(String eventType, Inventory inventory) {
        Product p = inventory.getProduct();
        Instant now = Instant.now();
        UUID id = UUID.randomUUID();
        InventoryChangedEvent event = new InventoryChangedEvent(id, eventType, now, p.getMerchantId(),
                p.getSku(), p.getName(), p.getPrice(), inventory.getQuantity(), p.isActive(), inventory.getVersion());
        String payload = objectMapper.writeValueAsString(event);
        return repository.save(new SyncEvent(id, p.getMerchantId(), eventType, p.getSku(), payload, now));
    }

    public InventoryChangedEvent read(SyncEvent event) {
        return objectMapper.readValue(event.getPayload(), InventoryChangedEvent.class);
    }
}
