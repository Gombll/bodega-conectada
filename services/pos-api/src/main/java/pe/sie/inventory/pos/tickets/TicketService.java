package pe.sie.inventory.pos.tickets;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.sie.inventory.pos.catalog.Product;
import pe.sie.inventory.pos.catalog.ProductRepository;
import pe.sie.inventory.pos.inventory.InventoryMovement;
import pe.sie.inventory.pos.inventory.InventoryMovementRepository;
import pe.sie.inventory.pos.orders.CustomerOrder;
import pe.sie.inventory.pos.orders.OrderRepository;
import pe.sie.inventory.pos.orders.OrderStatus;
import pe.sie.inventory.pos.sales.Sale;
import pe.sie.inventory.pos.sales.SaleRepository;
import pe.sie.inventory.pos.user.User;
import pe.sie.inventory.pos.user.UserRepository;

/**
 * Vista de lectura que une las ventas del mostrador y los pedidos de la app de delivery de un día, con el
 * nombre de cada producto, quién vendió y cuánto stock había antes y después de cada línea (RF09, RF12).
 * No escribe nada: solo junta datos que ya existen en sales, orders e inventory_movements.
 */
@Service
public class TicketService {

    static final ZoneId LIMA = ZoneId.of("America/Lima");
    private static final int MAX_PER_CHANNEL = 500;

    public enum Channel { STORE, APP }

    public record TicketLine(Long productId, String sku, String productName, int quantity, BigDecimal unitPrice,
                             BigDecimal subtotal, Integer stockBefore, Integer stockAfter) {}

    public record Ticket(String id, Long sourceId, Channel channel, String reference, String status, BigDecimal total,
                         Instant createdAt, String soldBy, String rejectReason, int units, List<TicketLine> lines) {}

    public record Summary(int storeTickets, BigDecimal storeTotal, int appTickets, BigDecimal appTotal,
                          int rejectedTickets, int unitsOut) {}

    public record TicketsResponse(LocalDate date, Summary summary, List<Ticket> tickets) {}

    private final SaleRepository saleRepository;
    private final OrderRepository orderRepository;
    private final InventoryMovementRepository movementRepository;
    private final ProductRepository productRepository;
    private final UserRepository userRepository;

    public TicketService(SaleRepository saleRepository, OrderRepository orderRepository,
                         InventoryMovementRepository movementRepository, ProductRepository productRepository,
                         UserRepository userRepository) {
        this.saleRepository = saleRepository;
        this.orderRepository = orderRepository;
        this.movementRepository = movementRepository;
        this.productRepository = productRepository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public TicketsResponse day(Long merchantId, LocalDate date, Channel channel) {
        Instant from = date.atStartOfDay(LIMA).toInstant();
        Instant to = date.plusDays(1).atStartOfDay(LIMA).toInstant();
        var limit = PageRequest.of(0, MAX_PER_CHANNEL);
        List<Sale> sales = saleRepository.findBetween(merchantId, from, to, limit);
        List<CustomerOrder> orders = orderRepository.findBetween(merchantId, from, to, limit);

        Map<String, InventoryMovement> movements = new HashMap<>();
        index(movements, "SALE", sales.stream().map(Sale::getId).toList());
        index(movements, "ORDER", orders.stream().map(CustomerOrder::getId).toList());

        Set<Long> productIds = new HashSet<>();
        sales.forEach(s -> s.getDetails().forEach(d -> productIds.add(d.getProductId())));
        orders.forEach(o -> o.getDetails().forEach(d -> { if (d.getProductId() != null) productIds.add(d.getProductId()); }));
        Map<Long, Product> products = productRepository.findAllById(productIds).stream()
                .collect(Collectors.toMap(Product::getId, Function.identity()));
        Map<Long, String> sellers = userRepository.findAllById(sales.stream().map(Sale::getSellerId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(User::getId, User::getUsername));

        List<Ticket> all = new ArrayList<>();
        for (Sale s : sales) {
            List<TicketLine> lines = s.getDetails().stream().map(d -> {
                Product p = products.get(d.getProductId());
                InventoryMovement m = movements.get(key("SALE", s.getId(), d.getProductId()));
                return new TicketLine(d.getProductId(), p != null ? p.getSku() : null, p != null ? p.getName() : null,
                        d.getQuantity(), d.getUnitPrice(), d.getSubtotal(),
                        m != null ? m.getQuantityBefore() : null, m != null ? m.getQuantityAfter() : null);
            }).toList();
            all.add(new Ticket("SALE-" + s.getId(), s.getId(), Channel.STORE, "Venta " + s.getId(), "CONFIRMED",
                    s.getTotal(), s.getCreatedAt(), sellers.get(s.getSellerId()), null, units(lines), lines));
        }
        for (CustomerOrder o : orders) {
            List<TicketLine> lines = o.getDetails().stream().map(d -> {
                Product p = d.getProductId() != null ? products.get(d.getProductId()) : null;
                InventoryMovement m = d.getProductId() != null ? movements.get(key("ORDER", o.getId(), d.getProductId())) : null;
                return new TicketLine(d.getProductId(), d.getSku(), p != null ? p.getName() : null, d.getQuantity(),
                        d.getUnitPrice(), d.getSubtotal(),
                        m != null ? m.getQuantityBefore() : null, m != null ? m.getQuantityAfter() : null);
            }).toList();
            all.add(new Ticket("ORDER-" + o.getId(), o.getId(), Channel.APP, o.getExternalOrderId(), o.getStatus().name(),
                    o.getTotal(), o.getCreatedAt(), null, o.getRejectReason(), units(lines), lines));
        }
        all.sort(Comparator.comparing(Ticket::createdAt).reversed());

        Summary summary = summarize(all);
        List<Ticket> visible = channel == null ? all : all.stream().filter(t -> t.channel() == channel).toList();
        return new TicketsResponse(date, summary, visible);
    }

    private void index(Map<String, InventoryMovement> target, String type, List<Long> ids) {
        if (ids.isEmpty()) return;
        for (InventoryMovement m : movementRepository.findByReferenceTypeAndReferenceIdIn(type, ids)) {
            target.put(key(type, m.getReferenceId(), m.getProductId()), m);
        }
    }

    private static String key(String type, Long referenceId, Long productId) {
        return type + ":" + referenceId + ":" + productId;
    }

    private static int units(List<TicketLine> lines) {
        return lines.stream().mapToInt(TicketLine::quantity).sum();
    }

    private static Summary summarize(List<Ticket> tickets) {
        int storeCount = 0, appCount = 0, rejected = 0, unitsOut = 0;
        BigDecimal storeTotal = BigDecimal.ZERO, appTotal = BigDecimal.ZERO;
        for (Ticket t : tickets) {
            boolean counted = t.channel() == Channel.STORE || OrderStatus.CONFIRMED.name().equals(t.status());
            if (OrderStatus.REJECTED.name().equals(t.status())) rejected++;
            if (!counted) continue;
            unitsOut += t.units();
            if (t.channel() == Channel.STORE) { storeCount++; storeTotal = storeTotal.add(t.total()); }
            else { appCount++; appTotal = appTotal.add(t.total()); }
        }
        return new Summary(storeCount, storeTotal, appCount, appTotal, rejected, unitsOut);
    }
}
