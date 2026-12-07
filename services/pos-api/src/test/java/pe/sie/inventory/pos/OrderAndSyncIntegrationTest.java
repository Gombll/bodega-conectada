package pe.sie.inventory.pos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.client.ResourceAccessException;
import pe.sie.inventory.events.EventAck;
import pe.sie.inventory.events.SyncResult;
import pe.sie.inventory.pos.sync.*;

class OrderAndSyncIntegrationTest extends IntegrationTestSupport {

    @MockitoBean MiddlewareClient middlewareClient;
    @Autowired OutboxRelay relay;
    @Autowired SyncEventRepository eventRepository;
    @Autowired SyncErrorRepository errorRepository;

    private Map<String, Object> order(String externalId, String sku, int qty) {
        return Map.of("externalOrderId", externalId, "merchantId", BODEGA,
                "items", List.of(Map.of("sku", sku, "quantity", qty)));
    }

    private SyncEvent latestEventFor(String sku) {
        return eventRepository.findAll().stream().filter(e -> e.getSku().equals(sku))
                .max(java.util.Comparator.comparing(SyncEvent::getCreatedAt)).orElseThrow();
    }

    private void drainOutbox() {
        doAnswer(inv -> new EventAck(UUID.randomUUID(), EventAck.Status.ACCEPTED)).when(middlewareClient).send(any());
        while (relay.runOnce() > 0) { /* vacía el outbox */ }
    }

    @Test
    void cp05_pedidoDigital_descuentaStockYGeneraEventoDeSincronizacion() throws Exception {
        String admin = login("admin.bodega");
        String sistema = login("sistema");
        long id = createProduct(admin, BODEGA, 20);
        String sku = skuOf(admin, id);
        String ext = "RP-" + UUID.randomUUID();

        mvc.perform(jsonBody(post("/api/orders"), sistema, order(ext, sku, 1)).header("Idempotency-Key", ext))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.total").value(2.5));
        assertThat(stockOf(admin, id)).isEqualTo(19);

        SyncEvent event = latestEventFor(sku);
        assertThat(event.getStatus()).isEqualTo(SyncStatus.PENDING);
        assertThat(event.getPayload()).contains("\"quantity\":19");

        // mismo pedido otra vez: mismo resultado, sin descontar
        mvc.perform(jsonBody(post("/api/orders"), sistema, order(ext, sku, 1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));
        assertThat(stockOf(admin, id)).isEqualTo(19);
    }

    @Test
    void pedidoSinStock_seRechazaSinDescontar() throws Exception {
        String admin = login("admin.bodega");
        String sistema = login("sistema");
        long id = createProduct(admin, BODEGA, 1);
        String sku = skuOf(admin, id);

        mvc.perform(jsonBody(post("/api/orders"), sistema, order("RP-" + UUID.randomUUID(), sku, 2)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.reason").isNotEmpty());
        assertThat(stockOf(admin, id)).isEqualTo(1);
    }

    @Test
    void vendedorNoPuedeRegistrarPedidosDigitales() throws Exception {
        String vendedor = login("vendedor");
        mvc.perform(jsonBody(post("/api/orders"), vendedor, order("RP-x", "AGUA-625", 1)))
                .andExpect(status().isForbidden());
    }

    @Test
    void cp09_middlewareCaido_eventoQuedaPendienteConError_cp10_seRecupera() throws Exception {
        String admin = login("admin.bodega");
        String vendedor = login("vendedor");
        long id = createProduct(admin, BODEGA, 20);
        String sku = skuOf(admin, id);
        drainOutbox();

        // CP09: el middleware / API externa está desconectado
        doThrow(new ResourceAccessException("Connection refused")).when(middlewareClient).send(any());
        mvc.perform(jsonBody(post("/api/sales"), vendedor,
                Map.of("items", List.of(Map.of("productId", id, "quantity", 2))))).andExpect(status().isCreated());
        relay.runOnce();

        SyncEvent pending = latestEventFor(sku);
        assertThat(pending.getStatus()).isEqualTo(SyncStatus.PENDING);
        assertThat(pending.getAttempts()).isEqualTo(1);
        assertThat(pending.getNextAttemptAt()).isAfter(pending.getCreatedAt());
        assertThat(errorRepository.findBySyncEventIdOrderByCreatedAtAsc(pending.getId())).hasSize(1);
        assertThat(stockOf(admin, id)).isEqualTo(18); // la venta NO se perdió

        // CP10: se restablece la conexión; reintento manual + callback de éxito
        doAnswer(inv -> new EventAck(pending.getId(), EventAck.Status.ACCEPTED)).when(middlewareClient).send(any());
        mvc.perform(auth(post("/api/sync/retry/" + pending.getId()), admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"));
        relay.runOnce();
        assertThat(eventRepository.findById(pending.getId()).orElseThrow().getStatus()).isEqualTo(SyncStatus.SENT);

        String sistema = login("sistema");
        var ok = new SyncResult(pending.getId(), true, 1, null, false);
        mvc.perform(jsonBody(post("/internal/sync-events/" + pending.getId() + "/result"), sistema, ok))
                .andExpect(status().isNoContent());
        assertThat(eventRepository.findById(pending.getId()).orElseThrow().getStatus()).isEqualTo(SyncStatus.SYNCED);

        mvc.perform(auth(post("/api/sync/retry/" + pending.getId()), admin))
                .andExpect(status().isConflict());
    }

    @Test
    void cp08_callbackDuplicado_eIdempotencia_noCambiaEstado() throws Exception {
        String admin = login("admin.bodega");
        String sistema = login("sistema");
        long id = createProduct(admin, BODEGA, 5);
        SyncEvent event = latestEventFor(skuOf(admin, id));
        drainOutbox();

        var ok = new SyncResult(event.getId(), true, 1, null, false);
        for (int i = 0; i < 2; i++) {
            mvc.perform(jsonBody(post("/internal/sync-events/" + event.getId() + "/result"), sistema, ok))
                    .andExpect(status().isNoContent());
        }
        // un fallo tardío no revierte un evento ya sincronizado
        var late = new SyncResult(event.getId(), false, 2, "timeout", false);
        mvc.perform(jsonBody(post("/internal/sync-events/" + event.getId() + "/result"), sistema, late))
                .andExpect(status().isNoContent());
        assertThat(eventRepository.findById(event.getId()).orElseThrow().getStatus()).isEqualTo(SyncStatus.SYNCED);
        assertThat(stockOf(admin, id)).isEqualTo(5);
    }

    @Test
    void fallosInformadosPorMiddleware_quedanRegistradosYMarcanFailedAlAgotarse() throws Exception {
        String admin = login("admin.bodega");
        String sistema = login("sistema");
        long id = createProduct(admin, BODEGA, 5);
        SyncEvent event = latestEventFor(skuOf(admin, id));
        drainOutbox();

        mvc.perform(jsonBody(post("/internal/sync-events/" + event.getId() + "/result"), sistema,
                new SyncResult(event.getId(), false, 1, "Rappi 503", false))).andExpect(status().isNoContent());
        assertThat(eventRepository.findById(event.getId()).orElseThrow().getStatus()).isEqualTo(SyncStatus.RETRYING);

        mvc.perform(jsonBody(post("/internal/sync-events/" + event.getId() + "/result"), sistema,
                new SyncResult(event.getId(), false, 10, "Rappi 503", true))).andExpect(status().isNoContent());
        mvc.perform(auth(get("/api/sync/events/" + event.getId()), admin))
                .andExpect(jsonPath("$.event.status").value("FAILED"))
                .andExpect(jsonPath("$.errors.length()").value(2))
                .andExpect(jsonPath("$.errors[0].stage").value("TARGET"));
    }
}
