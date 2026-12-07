package pe.sie.inventory.pos.orders;

import java.math.BigDecimal;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.sie.inventory.events.DigitalOrderRequest;
import pe.sie.inventory.events.DigitalOrderResponse;
import pe.sie.inventory.pos.audit.AuditService;
import pe.sie.inventory.pos.catalog.Product;
import pe.sie.inventory.pos.catalog.ProductRepository;
import pe.sie.inventory.pos.common.ApiException;
import pe.sie.inventory.pos.inventory.Inventory;
import pe.sie.inventory.pos.inventory.InventoryRepository;
import pe.sie.inventory.pos.inventory.InventoryService;
import pe.sie.inventory.pos.inventory.MovementType;
import pe.sie.inventory.pos.merchant.MerchantRepository;

/**
 * Escenario B (pedido digital). Bloquea las existencias de todos los ítems, decide con el stock REAL
 * y confirma (descontando) o rechaza el pedido completo. El externalOrderId hace la operación idempotente.
 */
@Service
public class OrderService {

    private final OrderRepository orderRepository;
    private final ProductRepository productRepository;
    private final InventoryRepository inventoryRepository;
    private final MerchantRepository merchantRepository;
    private final InventoryService inventoryService;
    private final AuditService audit;

    public OrderService(OrderRepository orderRepository, ProductRepository productRepository,
                        InventoryRepository inventoryRepository, MerchantRepository merchantRepository,
                        InventoryService inventoryService, AuditService audit) {
        this.orderRepository = orderRepository;
        this.productRepository = productRepository;
        this.inventoryRepository = inventoryRepository;
        this.merchantRepository = merchantRepository;
        this.inventoryService = inventoryService;
        this.audit = audit;
    }

    public record Result(CustomerOrder order, boolean replayed) {}

    @Transactional
    public Result register(DigitalOrderRequest request) {
        validate(request);
        var existing = orderRepository.findByExternalOrderId(request.externalOrderId());
        if (existing.isPresent()) {
            return new Result(existing.get(), true);
        }
        Long merchantId = request.merchantId();
        if (!merchantRepository.existsById(merchantId)) throw ApiException.notFound("Comercio", merchantId);

        Map<String, Integer> quantities = new TreeMap<>();
        request.items().forEach(i -> quantities.merge(i.sku().trim().toUpperCase(), i.quantity(), Integer::sum));
        Map<String, Product> products = new HashMap<>();
        productRepository.findByMerchantIdAndSkuIn(merchantId, quantities.keySet())
                .forEach(p -> products.put(p.getSku(), p));

        CustomerOrder order = orderRepository.saveAndFlush(
                new CustomerOrder(merchantId, request.externalOrderId(), "RAPPI"));

        // 1) Bloquear en orden de productId y verificar disponibilidad real.
        List<String> problems = new ArrayList<>();
        List<Product> ordered = new ArrayList<>(products.values());
        ordered.sort(Comparator.comparing(Product::getId));
        Map<Long, Integer> available = new HashMap<>();
        for (Product p : ordered) {
            Inventory inv = inventoryRepository.lockByProductId(p.getId()).orElseThrow();
            available.put(p.getId(), inv.getQuantity());
        }
        for (var e : quantities.entrySet()) {
            Product p = products.get(e.getKey());
            if (p == null) problems.add(e.getKey() + ": no existe");
            else if (!p.isActive()) problems.add(e.getKey() + ": desactivado");
            else if (available.get(p.getId()) < e.getValue())
                problems.add(e.getKey() + ": disponible " + available.get(p.getId()) + ", solicitado " + e.getValue());
        }

        // 2) Confirmar (descontando) o rechazar todo el pedido.
        for (var e : quantities.entrySet()) {
            Product p = products.get(e.getKey());
            BigDecimal price = p != null ? p.getPrice() : BigDecimal.ZERO;
            order.addDetail(new OrderDetail(p != null ? p.getId() : null, e.getKey(), e.getValue(), price));
            if (problems.isEmpty()) {
                inventoryService.apply(p.getId(), MovementType.OUT, e.getValue(), "Pedido digital Rappi",
                        "ORDER", order.getId());
            }
        }
        if (problems.isEmpty()) {
            order.confirm();
        } else {
            order.reject("Stock insuficiente o producto no disponible: " + String.join("; ", problems));
        }
        audit.log(merchantId, "ORDER_" + order.getStatus(), "order", order.getId(),
                "external=" + order.getExternalOrderId() + (order.getRejectReason() != null ? " " + order.getRejectReason() : ""));
        return new Result(order, false);
    }

    public static DigitalOrderResponse toResponse(CustomerOrder o) {
        return new DigitalOrderResponse(o.getExternalOrderId(), o.getId(),
                DigitalOrderResponse.Status.valueOf(o.getStatus().name()), o.getTotal(), o.getRejectReason());
    }

    private static void validate(DigitalOrderRequest r) {
        if (r == null || r.externalOrderId() == null || r.externalOrderId().isBlank() || r.externalOrderId().length() > 80) {
            throw ApiException.badRequest("VALIDATION_ERROR", "externalOrderId es obligatorio (máx. 80)");
        }
        if (r.merchantId() == null) throw ApiException.badRequest("VALIDATION_ERROR", "merchantId es obligatorio");
        if (r.items() == null || r.items().isEmpty() || r.items().size() > 100) {
            throw ApiException.badRequest("VALIDATION_ERROR", "El pedido debe tener entre 1 y 100 ítems");
        }
        for (var i : r.items()) {
            if (i == null || i.sku() == null || i.sku().isBlank() || i.quantity() <= 0 || i.quantity() > 10000) {
                throw ApiException.badRequest("VALIDATION_ERROR", "Ítem inválido: sku obligatorio y cantidad entre 1 y 10000");
            }
        }
    }
}
