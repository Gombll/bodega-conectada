package pe.sie.inventory.pos.dashboard;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import pe.sie.inventory.pos.catalog.ProductRepository;
import pe.sie.inventory.pos.inventory.InventoryRepository;
import pe.sie.inventory.pos.orders.OrderRepository;
import pe.sie.inventory.pos.orders.OrderStatus;
import pe.sie.inventory.pos.sales.SaleRepository;
import pe.sie.inventory.pos.security.MerchantAccessGuard;
import pe.sie.inventory.pos.sync.SyncEventRepository;
import pe.sie.inventory.pos.sync.SyncStatus;

@RestController
@RequestMapping("/api/dashboard")
@Tag(name = "Indicadores", description = "RF15")
public class DashboardController {

    private static final ZoneId LIMA = ZoneId.of("America/Lima");

    public record SyncIndicators(long pending, long sent, long retrying, long synced, long failed,
                                 BigDecimal successRatePercent) {}

    public record Dashboard(Long merchantId, long activeProducts, long totalUnits, long lowStockProducts,
                            long salesToday, BigDecimal salesAmountToday, String currency,
                            long ordersConfirmedToday, long ordersRejectedToday, SyncIndicators sync,
                            Instant generatedAt) {}

    private final ProductRepository productRepository;
    private final InventoryRepository inventoryRepository;
    private final SaleRepository saleRepository;
    private final OrderRepository orderRepository;
    private final SyncEventRepository syncEventRepository;
    private final MerchantAccessGuard guard;

    public DashboardController(ProductRepository productRepository, InventoryRepository inventoryRepository,
                               SaleRepository saleRepository, OrderRepository orderRepository,
                               SyncEventRepository syncEventRepository, MerchantAccessGuard guard) {
        this.productRepository = productRepository;
        this.inventoryRepository = inventoryRepository;
        this.saleRepository = saleRepository;
        this.orderRepository = orderRepository;
        this.syncEventRepository = syncEventRepository;
        this.guard = guard;
    }

    @GetMapping
    @Operation(summary = "Indicadores del comercio (o globales para roles de supervisión)")
    @Transactional(readOnly = true)
    public Dashboard get(@RequestParam(required = false) Long merchantId) {
        Long m = guard.resolve(merchantId);
        Instant startOfDay = LocalDate.now(LIMA).atStartOfDay(LIMA).toInstant();

        long synced = syncEventRepository.countByStatus(m, SyncStatus.SYNCED);
        long failed = syncEventRepository.countByStatus(m, SyncStatus.FAILED);
        long retrying = syncEventRepository.countByStatus(m, SyncStatus.RETRYING);
        long finished = synced + failed;
        BigDecimal rate = finished == 0 ? null
                : BigDecimal.valueOf(synced * 100.0 / finished).setScale(2, RoundingMode.HALF_UP);

        return new Dashboard(m,
                m == null ? productRepository.countByActiveTrue() : productRepository.countByMerchantIdAndActiveTrue(m),
                inventoryRepository.totalUnits(m),
                inventoryRepository.findLowStock(m).size(),
                saleRepository.countSince(m, startOfDay),
                saleRepository.amountSince(m, startOfDay),
                "PEN",
                orderRepository.countSince(m, OrderStatus.CONFIRMED, startOfDay),
                orderRepository.countSince(m, OrderStatus.REJECTED, startOfDay),
                new SyncIndicators(syncEventRepository.countByStatus(m, SyncStatus.PENDING),
                        syncEventRepository.countByStatus(m, SyncStatus.SENT), retrying, synced, failed, rate),
                Instant.now());
    }
}
