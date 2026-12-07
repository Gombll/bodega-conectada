package pe.sie.inventory.pos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import pe.sie.inventory.pos.audit.AuditLogRepository;
import pe.sie.inventory.pos.inventory.InventoryMovementRepository;

class SaleIntegrationTest extends IntegrationTestSupport {

    @Autowired InventoryMovementRepository movementRepository;
    @Autowired AuditLogRepository auditRepository;

    private Map<String, Object> sale(long productId, int qty) {
        return Map.of("items", List.of(Map.of("productId", productId, "quantity", qty)));
    }

    @Test
    void cp04_ventaPresencial_descuentaStock() throws Exception {
        String admin = login("admin.bodega");
        String vendedor = login("vendedor");
        long id = createProduct(admin, BODEGA, 20);

        mvc.perform(jsonBody(post("/api/sales"), vendedor, sale(id, 3)).header("Idempotency-Key", UUID.randomUUID().toString()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.total").value(7.5))
                .andExpect(jsonPath("$.currency").value("PEN"));
        assertThat(stockOf(admin, id)).isEqualTo(17);
    }

    @Test
    void cp06_ventaSuperiorAlStock_rechazadaSinDescontarNada() throws Exception {
        String admin = login("admin.bodega");
        String vendedor = login("vendedor");
        long a = createProduct(admin, BODEGA, 10);
        long b = createProduct(admin, BODEGA, 2);

        var body = Map.of("items", List.of(Map.of("productId", a, "quantity", 5), Map.of("productId", b, "quantity", 3)));
        mvc.perform(jsonBody(post("/api/sales"), vendedor, body))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_STOCK"));
        // la transacción completa se revierte: ni siquiera el ítem con stock suficiente se descuenta
        assertThat(stockOf(admin, a)).isEqualTo(10);
        assertThat(stockOf(admin, b)).isEqualTo(2);
    }

    @Test
    void cp07_ventasSimultaneas_sinSobreventa() throws Exception {
        String admin = login("admin.bodega");
        String vendedor = login("vendedor");
        long id = createProduct(admin, BODEGA, 10);

        int threads = 16; // 16 ventas de 1 unidad contra un stock de 10
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> results = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            results.add(pool.submit(() -> {
                start.await();
                return mvc.perform(jsonBody(post("/api/sales"), vendedor, sale(id, 1))
                        .header("Idempotency-Key", UUID.randomUUID().toString())).andReturn().getResponse().getStatus();
            }));
        }
        start.countDown();
        int created = 0, rejected = 0;
        for (Future<Integer> f : results) {
            int s = f.get(60, TimeUnit.SECONDS);
            if (s == 201) created++;
            else if (s == 422) rejected++;
        }
        pool.shutdown();

        assertThat(created).isEqualTo(10);
        assertThat(rejected).isEqualTo(6);
        assertThat(stockOf(admin, id)).isZero();
    }

    @Test
    void ventaReintentadaConMismaClave_noDescuentaDosVeces() throws Exception {
        String admin = login("admin.bodega");
        String vendedor = login("vendedor");
        long id = createProduct(admin, BODEGA, 20);
        String key = UUID.randomUUID().toString();

        var first = read(mvc.perform(jsonBody(post("/api/sales"), vendedor, sale(id, 2)).header("Idempotency-Key", key))
                .andExpect(status().isCreated()).andReturn());
        var second = read(mvc.perform(jsonBody(post("/api/sales"), vendedor, sale(id, 2)).header("Idempotency-Key", key))
                .andExpect(status().isOk()).andReturn());
        assertThat(second.get("id").asLong()).isEqualTo(first.get("id").asLong());
        assertThat(stockOf(admin, id)).isEqualTo(18);
    }

    @Test
    void cp12_modificarInventario_generaMovimientoYAuditoria() throws Exception {
        String admin = login("admin.bodega");
        long id = createProduct(admin, BODEGA, 20);
        long before = movementRepository.countByProductId(id);

        mvc.perform(jsonBody(post("/api/inventory/movements"), admin,
                        Map.of("productId", id, "type", "ADJUSTMENT", "quantity", 15, "reason", "Conteo físico")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.quantityBefore").value(20))
                .andExpect(jsonPath("$.quantityAfter").value(15))
                .andExpect(jsonPath("$.quantity").value(-5))
                .andExpect(jsonPath("$.username").value("admin.bodega"));

        assertThat(movementRepository.countByProductId(id)).isEqualTo(before + 1);
        assertThat(auditRepository.countByEntityAndEntityId("inventory", String.valueOf(id))).isGreaterThanOrEqualTo(2);
        mvc.perform(jsonBody(post("/api/inventory/movements"), admin,
                        Map.of("productId", id, "type", "OUT", "quantity", 16)))
                .andExpect(status().isUnprocessableContent());
    }

    @Test
    void alertaDeStockBajo_yDashboard() throws Exception {
        String admin = login("admin.bodega");
        String vendedor = login("vendedor");
        long id = createProduct(admin, BODEGA, 4); // umbral 3
        mvc.perform(jsonBody(post("/api/sales"), vendedor, sale(id, 1))).andExpect(status().isCreated());

        var alerts = read(mvc.perform(auth(get("/api/alerts/low-stock"), admin)).andReturn());
        boolean found = false;
        for (var a : alerts) if (a.get("productId").asLong() == id) found = true;
        assertThat(found).isTrue();

        mvc.perform(auth(get("/api/dashboard"), admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.merchantId").value(BODEGA))
                .andExpect(jsonPath("$.salesToday").isNumber())
                .andExpect(jsonPath("$.lowStockProducts").isNumber());
    }
}
