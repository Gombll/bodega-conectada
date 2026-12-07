package pe.sie.inventory.rappimock.catalog;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import pe.sie.inventory.events.CatalogItemUpdate;
import pe.sie.inventory.rappimock.config.OutageSwitch;

@RestController
@RequestMapping("/mock/catalog")
@Tag(name = "Catálogo Rappi (simulado)")
public class CatalogController {

    public record CatalogItemView(Long merchantId, String sku, String name, BigDecimal price, String currency,
                                  int stock, boolean available, long stockVersion, Instant updatedAt) {
        static CatalogItemView from(CatalogItem c) {
            return new CatalogItemView(c.getMerchantId(), c.getSku(), c.getName(), c.getPrice(), "PEN", c.getStock(),
                    c.isActive() && c.getStock() > 0, c.getStockVersion(), c.getUpdatedAt());
        }
    }

    public record UpsertResult(boolean applied, String reason, CatalogItemView item) {}

    private final CatalogItemRepository repository;
    private final OutageSwitch outage;

    public CatalogController(CatalogItemRepository repository, OutageSwitch outage) {
        this.repository = repository;
        this.outage = outage;
    }

    @GetMapping
    @Operation(summary = "Catálogo visible para clientes")
    public List<CatalogItemView> list(@RequestParam(required = false) Long merchantId) {
        var items = merchantId == null ? repository.findAllByOrderByMerchantIdAscNameAsc()
                : repository.findByMerchantIdOrderByName(merchantId);
        return items.stream().map(CatalogItemView::from).toList();
    }

    @GetMapping("/{merchantId}/{sku}")
    public CatalogItemView get(@PathVariable Long merchantId, @PathVariable String sku) {
        return repository.findByMerchantIdAndSku(merchantId, sku).map(CatalogItemView::from)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Ítem no encontrado"));
    }

    @PutMapping("/{merchantId}/{sku}")
    @Operation(summary = "Crear/actualizar ítem (lo usa el middleware). Ignora versiones de stock antiguas.")
    @Transactional
    public UpsertResult upsert(@PathVariable Long merchantId, @PathVariable String sku,
                               @RequestBody CatalogItemUpdate update) {
        if (outage.isDown()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Caída simulada de la plataforma");
        }
        if (update == null || update.name() == null || update.price() == null || update.stock() < 0) {
            throw new IllegalArgumentException("name, price y stock (>= 0) son obligatorios");
        }
        CatalogItem item = repository.lock(merchantId, sku).orElse(null);
        if (item == null) {
            try {
                CatalogItem created = new CatalogItem(merchantId, sku);
                created.apply(update.name(), update.price(), update.stock(), update.active(), update.stockVersion());
                return new UpsertResult(true, "CREATED", CatalogItemView.from(repository.saveAndFlush(created)));
            } catch (DataIntegrityViolationException race) {
                item = repository.lock(merchantId, sku).orElseThrow();
            }
        }
        if (update.stockVersion() < item.getStockVersion()) {
            // entrega fuera de orden: ya existe un estado más reciente
            return new UpsertResult(false, "STALE_VERSION", CatalogItemView.from(item));
        }
        item.apply(update.name(), update.price(), update.stock(), update.active(), update.stockVersion());
        return new UpsertResult(true, "UPDATED", CatalogItemView.from(item));
    }
}
