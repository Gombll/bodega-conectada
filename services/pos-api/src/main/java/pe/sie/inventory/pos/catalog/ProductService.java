package pe.sie.inventory.pos.catalog;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.sie.inventory.events.InventoryChangedEvent;
import pe.sie.inventory.pos.audit.AuditService;
import pe.sie.inventory.pos.catalog.CatalogDtos.CreateProductRequest;
import pe.sie.inventory.pos.catalog.CatalogDtos.UpdateProductRequest;
import pe.sie.inventory.pos.common.ApiException;
import pe.sie.inventory.pos.inventory.Inventory;
import pe.sie.inventory.pos.inventory.InventoryRepository;
import pe.sie.inventory.pos.inventory.InventoryService;
import pe.sie.inventory.pos.inventory.MovementType;
import pe.sie.inventory.pos.merchant.MerchantRepository;
import pe.sie.inventory.pos.sync.OutboxService;

/** RF05. Todo cambio relevante del producto se publica al outbox para sincronizar el catálogo. */
@Service
public class ProductService {

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final MerchantRepository merchantRepository;
    private final InventoryRepository inventoryRepository;
    private final InventoryService inventoryService;
    private final OutboxService outboxService;
    private final AuditService audit;

    public ProductService(ProductRepository productRepository, CategoryRepository categoryRepository,
                          MerchantRepository merchantRepository, InventoryRepository inventoryRepository,
                          InventoryService inventoryService, OutboxService outboxService, AuditService audit) {
        this.productRepository = productRepository;
        this.categoryRepository = categoryRepository;
        this.merchantRepository = merchantRepository;
        this.inventoryRepository = inventoryRepository;
        this.inventoryService = inventoryService;
        this.outboxService = outboxService;
        this.audit = audit;
    }

    /** Crea producto + inventario. El control de acceso lo hace el llamador. */
    @Transactional
    public Product create(Long merchantId, CreateProductRequest r) {
        if (!merchantRepository.existsById(merchantId)) throw ApiException.notFound("Comercio", merchantId);
        String sku = r.sku().trim().toUpperCase();
        if (productRepository.existsByMerchantIdAndSku(merchantId, sku)) {
            throw ApiException.conflict("SKU_EXISTS", "Ya existe un producto con SKU " + sku);
        }
        Category category = resolveCategory(merchantId, r.categoryId());
        int threshold = r.lowStockThreshold() != null ? r.lowStockThreshold() : 5;
        Product product = productRepository.saveAndFlush(new Product(merchantId, category, sku, r.name().trim(),
                r.description(), r.price(), threshold));
        Inventory inventory = inventoryService.createFor(product);
        audit.log(merchantId, "CREATE", "product", product.getId(), "sku=" + sku);

        int initial = r.initialStock() != null ? r.initialStock() : 0;
        if (initial > 0) {
            inventoryService.apply(product.getId(), MovementType.IN, initial, "Stock inicial", "PRODUCT", product.getId());
        } else {
            outboxService.enqueue(InventoryChangedEvent.PRODUCT_UPSERTED, inventory);
        }
        return product;
    }

    @Transactional
    public Product update(Product product, UpdateProductRequest r) {
        product.setCategory(resolveCategory(product.getMerchantId(), r.categoryId()));
        product.setName(r.name().trim());
        product.setDescription(r.description());
        product.setPrice(r.price());
        product.setLowStockThreshold(r.lowStockThreshold());
        if (r.active() != null) product.setActive(r.active());
        productRepository.saveAndFlush(product);
        audit.log(product.getMerchantId(), "UPDATE", "product", product.getId(), "sku=" + product.getSku());
        publish(product);
        return product;
    }

    /** DELETE lógico: el producto deja de venderse y desaparece del catálogo de Rappi. */
    @Transactional
    public void deactivate(Product product) {
        if (!product.isActive()) return;
        product.setActive(false);
        productRepository.saveAndFlush(product);
        audit.log(product.getMerchantId(), "DEACTIVATE", "product", product.getId(), "sku=" + product.getSku());
        publish(product);
    }

    private void publish(Product product) {
        Inventory inventory = inventoryRepository.findByProductId(product.getId())
                .orElseThrow(() -> ApiException.notFound("Inventario del producto", product.getId()));
        outboxService.enqueue(InventoryChangedEvent.PRODUCT_UPSERTED, inventory);
    }

    private Category resolveCategory(Long merchantId, Long categoryId) {
        if (categoryId == null) return null;
        Category c = categoryRepository.findById(categoryId)
                .orElseThrow(() -> ApiException.notFound("Categoría", categoryId));
        if (!c.getMerchantId().equals(merchantId)) {
            throw ApiException.badRequest("CATEGORY_MISMATCH", "La categoría pertenece a otro comercio");
        }
        return c;
    }
}
