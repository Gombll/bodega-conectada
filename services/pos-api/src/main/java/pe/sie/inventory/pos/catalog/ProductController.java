package pe.sie.inventory.pos.catalog;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import pe.sie.inventory.pos.catalog.CatalogDtos.*;
import pe.sie.inventory.pos.common.ApiException;
import pe.sie.inventory.pos.common.PageResponse;
import pe.sie.inventory.pos.inventory.Inventory;
import pe.sie.inventory.pos.inventory.InventoryRepository;
import pe.sie.inventory.pos.security.MerchantAccessGuard;

@RestController
@RequestMapping("/api/products")
@Tag(name = "Productos", description = "RF05")
public class ProductController {

    private final ProductRepository productRepository;
    private final InventoryRepository inventoryRepository;
    private final ProductService productService;
    private final MerchantAccessGuard guard;

    public ProductController(ProductRepository productRepository, InventoryRepository inventoryRepository,
                             ProductService productService, MerchantAccessGuard guard) {
        this.productRepository = productRepository;
        this.inventoryRepository = inventoryRepository;
        this.productService = productService;
        this.guard = guard;
    }

    @GetMapping
    @Operation(summary = "Listar productos")
    @Transactional(readOnly = true)
    public PageResponse<ProductResponse> list(@RequestParam(required = false) Long merchantId,
                                              @RequestParam(required = false) String q,
                                              @RequestParam(defaultValue = "false") boolean includeInactive,
                                              @RequestParam(defaultValue = "0") int page,
                                              @RequestParam(defaultValue = "50") int size) {
        Long effective = guard.resolve(merchantId);
        var result = productRepository.search(effective, q == null || q.isBlank() ? null : q.trim(),
                includeInactive, PageRequest.of(page, Math.min(size, 200), Sort.by("name")));
        return PageResponse.of(result, p -> ProductResponse.from(p, stockOf(p)));
    }

    @GetMapping("/{id}")
    @Transactional(readOnly = true)
    public ProductResponse get(@PathVariable Long id) {
        Product p = load(id);
        return ProductResponse.from(p, stockOf(p));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN_GENERAL','ADMIN_COMERCIO')")
    @Operation(summary = "Registrar producto (con stock inicial opcional)")
    public ProductResponse create(@Valid @RequestBody CreateProductRequest request) {
        Long merchantId = guard.require(request.merchantId());
        Product p = productService.create(merchantId, request);
        return get(p.getId());
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN_GENERAL','ADMIN_COMERCIO')")
    @Operation(summary = "Actualizar producto")
    public ProductResponse update(@PathVariable Long id, @Valid @RequestBody UpdateProductRequest request) {
        productService.update(load(id), request);
        return get(id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAnyRole('ADMIN_GENERAL','ADMIN_COMERCIO')")
    @Operation(summary = "Desactivar producto (borrado lógico)")
    public void deactivate(@PathVariable Long id) {
        productService.deactivate(load(id));
    }

    private Product load(Long id) {
        Product p = productRepository.findById(id).orElseThrow(() -> ApiException.notFound("Producto", id));
        guard.check(p.getMerchantId());
        return p;
    }

    private Integer stockOf(Product p) {
        return inventoryRepository.findByProductId(p.getId()).map(Inventory::getQuantity).orElse(null);
    }
}
