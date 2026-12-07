package pe.sie.inventory.pos.inventory;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import pe.sie.inventory.pos.catalog.Product;
import pe.sie.inventory.pos.catalog.ProductRepository;
import pe.sie.inventory.pos.common.ApiException;
import pe.sie.inventory.pos.common.PageResponse;
import pe.sie.inventory.pos.inventory.InventoryDtos.*;
import pe.sie.inventory.pos.security.MerchantAccessGuard;

@RestController
@Tag(name = "Inventario", description = "Existencias, movimientos y alertas de stock bajo (RF06, RF11, RF12)")
public class InventoryController {

    private final InventoryRepository inventoryRepository;
    private final InventoryMovementRepository movementRepository;
    private final ProductRepository productRepository;
    private final InventoryService inventoryService;
    private final MerchantAccessGuard guard;

    public InventoryController(InventoryRepository inventoryRepository, InventoryMovementRepository movementRepository,
                               ProductRepository productRepository, InventoryService inventoryService,
                               MerchantAccessGuard guard) {
        this.inventoryRepository = inventoryRepository;
        this.movementRepository = movementRepository;
        this.productRepository = productRepository;
        this.inventoryService = inventoryService;
        this.guard = guard;
    }

    @GetMapping("/api/inventory")
    @Operation(summary = "Consultar existencias")
    @Transactional(readOnly = true)
    public PageResponse<InventoryResponse> list(@RequestParam(required = false) Long merchantId,
                                                @RequestParam(required = false) String q,
                                                @RequestParam(defaultValue = "0") int page,
                                                @RequestParam(defaultValue = "50") int size) {
        Long effective = guard.resolve(merchantId);
        var result = inventoryRepository.search(effective, blankToNull(q),
                PageRequest.of(page, Math.min(size, 200), Sort.by("product.name")));
        return PageResponse.of(result, InventoryResponse::from);
    }

    @PostMapping("/api/inventory/movements")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN_GENERAL','ADMIN_COMERCIO')")
    @Operation(summary = "Registrar movimiento (entrada, salida o ajuste)")
    @Transactional
    public MovementResponse registerMovement(@Valid @RequestBody MovementRequest request) {
        Product product = productRepository.findById(request.productId())
                .orElseThrow(() -> ApiException.notFound("Producto", request.productId()));
        guard.check(product.getMerchantId());
        if (!product.isActive()) {
            throw ApiException.unprocessable("PRODUCT_INACTIVE", "El producto está desactivado");
        }
        String reason = request.reason() != null ? request.reason() : "Movimiento manual";
        return MovementResponse.from(inventoryService.apply(product.getId(), request.type(), request.quantity(),
                reason, "MANUAL", null));
    }

    @GetMapping("/api/inventory/movements")
    @Operation(summary = "Consultar movimientos de stock")
    @Transactional(readOnly = true)
    public PageResponse<MovementResponse> movements(@RequestParam(required = false) Long merchantId,
                                                    @RequestParam(required = false) Long productId,
                                                    @RequestParam(defaultValue = "0") int page,
                                                    @RequestParam(defaultValue = "50") int size) {
        Long effective = guard.resolve(merchantId);
        var result = movementRepository.search(effective, productId,
                PageRequest.of(page, Math.min(size, 200), Sort.by(Sort.Direction.DESC, "id")));
        return PageResponse.of(result, MovementResponse::from);
    }

    @GetMapping("/api/alerts/low-stock")
    @Operation(summary = "Productos con stock en o por debajo del umbral")
    @Transactional(readOnly = true)
    public List<InventoryResponse> lowStock(@RequestParam(required = false) Long merchantId) {
        return inventoryRepository.findLowStock(guard.resolve(merchantId)).stream()
                .map(InventoryResponse::from).toList();
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
