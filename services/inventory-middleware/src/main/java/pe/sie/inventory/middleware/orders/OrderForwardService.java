package pe.sie.inventory.middleware.orders;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import pe.sie.inventory.events.DigitalOrderRequest;
import pe.sie.inventory.events.DigitalOrderResponse;
import pe.sie.inventory.middleware.clients.PosApiClient;
import tools.jackson.databind.ObjectMapper;

/**
 * Escenario B: valida el pedido de Rappi y lo reenvía a pos-api, que decide con el stock real.
 * Un pedido repetido (mismo externalOrderId) devuelve la respuesta guardada sin volver a llamar a pos-api.
 */
@Service
public class OrderForwardService {

    private static final Logger log = LoggerFactory.getLogger(OrderForwardService.class);

    private final ProcessedOrderRepository repository;
    private final PosApiClient posApiClient;
    private final ObjectMapper objectMapper;

    public OrderForwardService(ProcessedOrderRepository repository, PosApiClient posApiClient, ObjectMapper objectMapper) {
        this.repository = repository;
        this.posApiClient = posApiClient;
        this.objectMapper = objectMapper;
    }

    public DigitalOrderResponse forward(String idempotencyKey, DigitalOrderRequest request) {
        validate(idempotencyKey, request);
        var cached = repository.findById(request.externalOrderId());
        if (cached.isPresent()) {
            log.info("Pedido duplicado {}: se devuelve la respuesta original", request.externalOrderId());
            return objectMapper.readValue(cached.get().getResponse(), DigitalOrderResponse.class);
        }
        DigitalOrderResponse response = posApiClient.createOrder(request);
        try {
            repository.save(new ProcessedOrder(request.externalOrderId(), request.merchantId(),
                    response.status().name(), objectMapper.writeValueAsString(response)));
        } catch (DataIntegrityViolationException race) {
            // otra petición concurrente con el mismo id ya lo guardó; pos-api también es idempotente
        }
        log.info("Pedido {} -> {}", request.externalOrderId(), response.status());
        return response;
    }

    private static void validate(String key, DigitalOrderRequest r) {
        if (r == null || r.externalOrderId() == null || r.externalOrderId().isBlank() || r.externalOrderId().length() > 80) {
            throw new IllegalArgumentException("externalOrderId es obligatorio (máx. 80)");
        }
        if (key == null || !key.equals(r.externalOrderId())) {
            throw new IllegalArgumentException("Idempotency-Key es obligatorio y debe coincidir con externalOrderId");
        }
        if (r.merchantId() == null) throw new IllegalArgumentException("merchantId es obligatorio");
        if (r.items() == null || r.items().isEmpty()) throw new IllegalArgumentException("El pedido no tiene ítems");
        for (var i : r.items()) {
            if (i == null || i.sku() == null || i.sku().isBlank() || i.quantity() <= 0) {
                throw new IllegalArgumentException("Ítem inválido: sku obligatorio y cantidad mayor que 0");
            }
        }
    }
}
