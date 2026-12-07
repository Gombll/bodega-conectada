package pe.sie.inventory.pos.sales;

import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.sie.inventory.pos.audit.AuditService;
import pe.sie.inventory.pos.catalog.Product;
import pe.sie.inventory.pos.catalog.ProductRepository;
import pe.sie.inventory.pos.common.ApiException;
import pe.sie.inventory.pos.inventory.InventoryService;
import pe.sie.inventory.pos.inventory.MovementType;
import pe.sie.inventory.pos.sales.SaleDtos.CreateSaleRequest;
import pe.sie.inventory.pos.security.CurrentUser;
import pe.sie.inventory.pos.security.MerchantAccessGuard;
import pe.sie.inventory.pos.user.UserRepository;

/**
 * Escenario A (venta presencial). Toda la venta es una transacción: si un ítem no tiene stock,
 * no se descuenta ninguno. La clave de idempotencia evita descontar dos veces la misma venta.
 */
@Service
public class SaleService {

    private final SaleRepository saleRepository;
    private final ProductRepository productRepository;
    private final UserRepository userRepository;
    private final InventoryService inventoryService;
    private final MerchantAccessGuard guard;
    private final CurrentUser currentUser;
    private final AuditService audit;

    public SaleService(SaleRepository saleRepository, ProductRepository productRepository,
                       UserRepository userRepository, InventoryService inventoryService,
                       MerchantAccessGuard guard, CurrentUser currentUser, AuditService audit) {
        this.saleRepository = saleRepository;
        this.productRepository = productRepository;
        this.userRepository = userRepository;
        this.inventoryService = inventoryService;
        this.guard = guard;
        this.currentUser = currentUser;
        this.audit = audit;
    }

    public record Result(SaleDtos.SaleResponse sale, boolean replayed) {}

    @Transactional
    public Result register(CreateSaleRequest request, String idempotencyKey) {
        String key = idempotencyKey != null && !idempotencyKey.isBlank() ? idempotencyKey.trim()
                : UUID.randomUUID().toString();
        var existing = saleRepository.findByClientRequestId(key);
        if (existing.isPresent()) {
            guard.check(existing.get().getMerchantId());
            return new Result(SaleDtos.SaleResponse.from(existing.get()), true);
        }

        Long merchantId = guard.require(request.merchantId());
        Long sellerId = userRepository.findByUsername(currentUser.username())
                .orElseThrow(() -> ApiException.forbidden("Usuario no registrado"))
                .getId();

        // Agrupa líneas repetidas y ordena por producto para bloquear siempre en el mismo orden (sin deadlocks).
        Map<Long, Integer> quantities = new TreeMap<>();
        request.items().forEach(i -> quantities.merge(i.productId(), i.quantity(), Integer::sum));

        Sale sale = saleRepository.saveAndFlush(new Sale(merchantId, sellerId, key));
        for (var entry : quantities.entrySet()) {
            Product product = productRepository.findById(entry.getKey())
                    .orElseThrow(() -> ApiException.notFound("Producto", entry.getKey()));
            if (!product.getMerchantId().equals(merchantId)) {
                throw ApiException.forbidden("El producto " + product.getId() + " pertenece a otro comercio");
            }
            if (!product.isActive()) {
                throw ApiException.unprocessable("PRODUCT_INACTIVE", "Producto desactivado: " + product.getSku());
            }
            inventoryService.apply(product.getId(), MovementType.OUT, entry.getValue(), "Venta presencial",
                    "SALE", sale.getId());
            sale.addDetail(new SaleDetail(product.getId(), entry.getValue(), product.getPrice()));
        }
        audit.log(merchantId, "CREATE", "sale", sale.getId(), "total=" + sale.getTotal() + " PEN items=" + quantities.size());
        return new Result(SaleDtos.SaleResponse.from(sale), false);
    }
}
