package pe.sie.inventory.pos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/** RF09/RF12: historial de ventas del mostrador y pedidos de la app con detalle y stock antes/después. */
class TicketIntegrationTest extends IntegrationTestSupport {

    private JsonNode find(JsonNode tickets, String id) {
        for (JsonNode t : tickets) if (t.get("id").asString().equals(id)) return t;
        throw new AssertionError("No se encontró el ticket " + id);
    }

    @Test
    void ventasYPedidosAparecenConDetalleYStockAntesDespues() throws Exception {
        String admin = login("admin.bodega");
        String vendedor = login("vendedor");
        String sistema = login("sistema");
        long id = createProduct(admin, BODEGA, 10);
        String sku = skuOf(admin, id);

        long saleId = read(mvc.perform(jsonBody(post("/api/sales"), vendedor,
                        Map.of("items", List.of(Map.of("productId", id, "quantity", 3))))
                        .header("Idempotency-Key", UUID.randomUUID().toString()))
                .andExpect(status().isCreated()).andReturn()).get("id").asLong();
        String okExt = "RP-" + UUID.randomUUID();
        mvc.perform(jsonBody(post("/api/orders"), sistema, Map.of("externalOrderId", okExt, "merchantId", BODEGA,
                        "items", List.of(Map.of("sku", sku, "quantity", 2)))))
                .andExpect(jsonPath("$.status").value("CONFIRMED"));
        String badExt = "RP-" + UUID.randomUUID();
        mvc.perform(jsonBody(post("/api/orders"), sistema, Map.of("externalOrderId", badExt, "merchantId", BODEGA,
                        "items", List.of(Map.of("sku", sku, "quantity", 50)))))
                .andExpect(jsonPath("$.status").value("REJECTED"));

        JsonNode body = read(mvc.perform(auth(get("/api/tickets"), admin)).andExpect(status().isOk()).andReturn());
        JsonNode tickets = body.get("tickets");

        JsonNode sale = find(tickets, "SALE-" + saleId);
        assertThat(sale.get("channel").asString()).isEqualTo("STORE");
        assertThat(sale.get("soldBy").asString()).isEqualTo("vendedor");
        JsonNode saleLine = sale.get("lines").get(0);
        assertThat(saleLine.get("productName").asString()).isEqualTo("Producto " + sku);
        assertThat(saleLine.get("quantity").asInt()).isEqualTo(3);
        assertThat(saleLine.get("stockBefore").asInt()).isEqualTo(10);
        assertThat(saleLine.get("stockAfter").asInt()).isEqualTo(7);

        JsonNode okOrder = null, badOrder = null;
        for (JsonNode t : tickets) {
            if (okExt.equals(t.get("reference").asString())) okOrder = t;
            if (badExt.equals(t.get("reference").asString())) badOrder = t;
        }
        assertThat(okOrder).isNotNull();
        assertThat(okOrder.get("channel").asString()).isEqualTo("APP");
        assertThat(okOrder.get("status").asString()).isEqualTo("CONFIRMED");
        assertThat(okOrder.get("lines").get(0).get("stockBefore").asInt()).isEqualTo(7);
        assertThat(okOrder.get("lines").get(0).get("stockAfter").asInt()).isEqualTo(5);

        assertThat(badOrder).isNotNull();
        assertThat(badOrder.get("status").asString()).isEqualTo("REJECTED");
        assertThat(badOrder.get("rejectReason").asString()).isNotBlank();
        assertThat(badOrder.get("lines").get(0).get("stockAfter").isNull()).isTrue();

        // filtro por canal
        JsonNode app = read(mvc.perform(auth(get("/api/tickets").param("channel", "APP"), admin)).andReturn()).get("tickets");
        for (JsonNode t : app) assertThat(t.get("channel").asString()).isEqualTo("APP");
        assertThat(body.get("summary").get("rejectedTickets").asInt()).isGreaterThanOrEqualTo(1);
    }

    @Test
    void vendedorNoVeElHistorialYOtroComercioRecibe403() throws Exception {
        mvc.perform(auth(get("/api/tickets"), login("vendedor"))).andExpect(status().isForbidden());
        mvc.perform(auth(get("/api/tickets").param("merchantId", String.valueOf(BODEGA)), login("admin.sol")))
                .andExpect(status().isForbidden());
    }
}
