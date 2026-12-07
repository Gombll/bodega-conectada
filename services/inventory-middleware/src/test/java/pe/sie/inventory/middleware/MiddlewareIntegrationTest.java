package pe.sie.inventory.middleware;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.client.ResourceAccessException;
import pe.sie.inventory.events.*;
import pe.sie.inventory.middleware.clients.PosApiClient;
import pe.sie.inventory.middleware.clients.RappiClient;
import pe.sie.inventory.middleware.events.InboundEventRepository;
import pe.sie.inventory.middleware.events.InboundStatus;
import pe.sie.inventory.middleware.events.SyncWorker;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MiddlewareIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired SyncWorker worker;
    @Autowired InboundEventRepository repository;
    @MockitoBean RappiClient rappiClient;
    @MockitoBean PosApiClient posApiClient;

    /** El worker procesa TODA la bandeja: cada prueba parte vacía para no depender del orden. */
    @BeforeEach
    void cleanInbox() {
        repository.deleteAll();
    }

    private static RequestPostProcessor system() {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_SISTEMA_EXTERNO"));
    }

    private InventoryChangedEvent event(String sku, int qty, long version) {
        return new InventoryChangedEvent(UUID.randomUUID(), InventoryChangedEvent.STOCK_CHANGED, Instant.now(), 1L,
                sku, "Producto " + sku, new BigDecimal("2.50"), qty, true, version);
    }

    private void send(InventoryChangedEvent e, int expectedStatus, String expectedAck) throws Exception {
        mvc.perform(post("/integration/events").with(system()).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(e)))
                .andExpect(status().is(expectedStatus))
                .andExpect(jsonPath("$.status").value(expectedAck));
    }

    @Test
    void cp08_eventoDuplicado_seAplicaUnaSolaVez() throws Exception {
        var e = event("SKU-DUP", 17, 3);
        send(e, 202, "ACCEPTED");
        send(e, 202, "ACCEPTED"); // reentrega antes de procesar: sigue siendo uno solo
        worker.runOnce();
        send(e, 200, "ALREADY_SYNCED"); // reentrega después de aplicar: no se reaplica
        worker.runOnce();

        verify(rappiClient, times(1)).upsertCatalogItem(eq(1L), eq("SKU-DUP"),
                eq(new CatalogItemUpdate("Producto SKU-DUP", new BigDecimal("2.50"), 17, true, 3)));
        verify(posApiClient, times(1)).reportResult(new SyncResult(e.eventId(), true, 1, null, false));
    }

    @Test
    void cp09_rappiCaido_reprogramaYNotificaFallo_cp10_seRecupera() throws Exception {
        var e = event("SKU-DOWN", 15, 4);
        doThrow(new ResourceAccessException("Connection refused"))
                .when(rappiClient).upsertCatalogItem(anyLong(), eq("SKU-DOWN"), any());
        send(e, 202, "ACCEPTED");
        worker.runOnce();

        var failed = repository.findById(e.eventId()).orElseThrow();
        assertThat(failed.getStatus()).isEqualTo(InboundStatus.FAILED);
        assertThat(failed.getNextAttemptAt()).isAfter(Instant.now());
        ArgumentCaptor<SyncResult> captor = ArgumentCaptor.forClass(SyncResult.class);
        verify(posApiClient).reportResult(captor.capture());
        assertThat(captor.getValue().success()).isFalse();
        assertThat(captor.getValue().finalFailure()).isFalse();

        // antes del backoff no se reintenta
        worker.runOnce();
        verify(rappiClient, times(1)).upsertCatalogItem(anyLong(), eq("SKU-DOWN"), any());

        // Rappi vuelve; pasado el backoff, se reintenta y se sincroniza
        doNothing().when(rappiClient).upsertCatalogItem(anyLong(), eq("SKU-DOWN"), any());
        worker.runOnce(Instant.now().plusSeconds(60));
        assertThat(repository.findById(e.eventId()).orElseThrow().getStatus()).isEqualTo(InboundStatus.SUCCEEDED);
        verify(posApiClient).reportResult(new SyncResult(e.eventId(), true, 2, null, false));
    }

    @Test
    void reintentosAgotados_marcaDead_yReenvioDesdePosLoReactiva() throws Exception {
        var e = event("SKU-DEAD", 5, 1);
        doThrow(new ResourceAccessException("timeout")).when(rappiClient).upsertCatalogItem(anyLong(), eq("SKU-DEAD"), any());
        send(e, 202, "ACCEPTED");
        Instant t = Instant.now();
        for (int i = 0; i < 3; i++) { // max-attempts=3 en el perfil de prueba
            worker.runOnce(t);
            t = t.plusSeconds(120);
        }
        assertThat(repository.findById(e.eventId()).orElseThrow().getStatus()).isEqualTo(InboundStatus.DEAD);
        verify(posApiClient).reportResult(argThat(r -> r.eventId().equals(e.eventId()) && r.finalFailure()));

        // reintento manual en pos-api => el outbox reenvía el mismo eventId
        send(e, 202, "ACCEPTED");
        assertThat(repository.findById(e.eventId()).orElseThrow().getStatus()).isEqualTo(InboundStatus.PENDING);
    }

    @Test
    void posCaidoAlNotificar_elAckQuedaPendienteYSeReintenta() throws Exception {
        var e = event("SKU-ACK", 9, 2);
        doThrow(new ResourceAccessException("pos down")).when(posApiClient).reportResult(any());
        send(e, 202, "ACCEPTED");
        worker.runOnce();
        assertThat(repository.findById(e.eventId()).orElseThrow().isAckPending()).isTrue();

        doNothing().when(posApiClient).reportResult(any());
        worker.runOnce();
        assertThat(repository.findById(e.eventId()).orElseThrow().isAckPending()).isFalse();
        verify(rappiClient, times(1)).upsertCatalogItem(anyLong(), eq("SKU-ACK"), any());
    }

    @Test
    void eventoInvalido_400_ySinToken_401() throws Exception {
        var bad = new InventoryChangedEvent(UUID.randomUUID(), "STOCK_CHANGED", Instant.now(), 1L, "X",
                "X", new BigDecimal("1.00"), -1, true, 1);
        mvc.perform(post("/integration/events").with(system()).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(bad)))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/integration/events").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/integration/events").with(jwt().authorities(new SimpleGrantedAuthority("ROLE_VENDEDOR")))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void pedidoDigital_seReenviaUnaVez_yRepetidoDevuelveLaMismaRespuesta() throws Exception {
        String ext = "RP-" + UUID.randomUUID();
        var req = new DigitalOrderRequest(ext, 1L, List.of(new DigitalOrderRequest.Item("AGUA-625", 1)));
        when(posApiClient.createOrder(any())).thenReturn(
                new DigitalOrderResponse(ext, 99L, DigitalOrderResponse.Status.CONFIRMED, new BigDecimal("1.50"), null));

        for (int i = 0; i < 2; i++) {
            mvc.perform(post("/integration/orders").with(system()).header("Idempotency-Key", ext)
                            .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(req)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("CONFIRMED"))
                    .andExpect(jsonPath("$.orderId").value(99));
        }
        verify(posApiClient, times(1)).createOrder(any());

        // sin Idempotency-Key => 400
        mvc.perform(post("/integration/orders").with(system()).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(req)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void pedidoConPosCaido_503() throws Exception {
        String ext = "RP-" + UUID.randomUUID();
        var req = new DigitalOrderRequest(ext, 1L, List.of(new DigitalOrderRequest.Item("AGUA-625", 1)));
        when(posApiClient.createOrder(any())).thenThrow(new ResourceAccessException("Connection refused"));
        mvc.perform(post("/integration/orders").with(system()).header("Idempotency-Key", ext)
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(req)))
                .andExpect(status().isServiceUnavailable());
    }
}
