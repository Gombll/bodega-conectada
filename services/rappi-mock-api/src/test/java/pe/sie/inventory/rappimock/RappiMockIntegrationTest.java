package pe.sie.inventory.rappimock;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.math.BigDecimal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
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
import pe.sie.inventory.events.DigitalOrderRequest;
import pe.sie.inventory.events.DigitalOrderResponse;
import pe.sie.inventory.rappimock.config.OutageSwitch;
import pe.sie.inventory.rappimock.orders.MiddlewareClient;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RappiMockIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired OutageSwitch outage;
    @MockitoBean MiddlewareClient middleware;

    @AfterEach
    void restore() { outage.set(false); }

    private static RequestPostProcessor system() {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_SISTEMA_EXTERNO"));
    }

    private void upsert(String sku, int stock, long version, int expected) throws Exception {
        mvc.perform(put("/mock/catalog/1/" + sku).with(system()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Item\",\"price\":1.50,\"stock\":" + stock
                                + ",\"active\":true,\"stockVersion\":" + version + "}"))
                .andExpect(status().is(expected));
    }

    private DigitalOrderResponse confirmed(DigitalOrderRequest req, long posId) {
        return new DigitalOrderResponse(req.externalOrderId(), posId, DigitalOrderResponse.Status.CONFIRMED,
                new BigDecimal("2.50"), null);
    }

    @Test
    void upsert_creaYActualiza_eIgnoraVersionesAntiguas() throws Exception {
        upsert("AGUA", 20, 1, 200);
        upsert("AGUA", 17, 2, 200);
        upsert("AGUA", 20, 1, 200); // un evento viejo llega tarde: no restaura el stock
        mvc.perform(get("/mock/catalog/1/AGUA"))
                .andExpect(jsonPath("$.stock").value(17))
                .andExpect(jsonPath("$.stockVersion").value(2));
    }

    @Test
    void caidaSimulada_503_yLuegoSeRecupera() throws Exception {
        outage.set(true);
        upsert("CAIDA", 5, 1, 503);
        outage.set(false);
        upsert("CAIDA", 5, 1, 200);
    }

    @Test
    void actualizarCatalogo_requiereSistemaExterno() throws Exception {
        mvc.perform(put("/mock/catalog/1/X").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(put("/mock/catalog/1/X").with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CLIENTE")))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void pedido_confirmadoPorPos() throws Exception {
        upsert("GASEOSA", 10, 1, 200);
        when(middleware.sendOrder(any())).thenAnswer(inv -> confirmed(inv.getArgument(0), 7L));
        mvc.perform(post("/mock/orders").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"merchantId\":1,\"items\":[{\"sku\":\"GASEOSA\",\"quantity\":1}]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.posOrderId").value(7));
    }

    @Test
    void pedido_sinStockVisible_seRechazaSinLlamarAlPos() throws Exception {
        upsert("ARROZ", 1, 1, 200);
        mvc.perform(post("/mock/orders").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"merchantId\":1,\"items\":[{\"sku\":\"ARROZ\",\"quantity\":5}]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("REJECTED"));
        verifyNoInteractions(middleware);
    }

    @Test
    void pedido_conMiddlewareCaido_quedaEnErrorYSePuedeReintentar() throws Exception {
        upsert("LECHE", 10, 1, 200);
        doThrow(new ResourceAccessException("down")).when(middleware).sendOrder(any());
        String body = mvc.perform(post("/mock/orders").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"merchantId\":1,\"items\":[{\"sku\":\"LECHE\",\"quantity\":1}]}"))
                .andExpect(jsonPath("$.status").value("ERROR"))
                .andReturn().getResponse().getContentAsString();
        String id = json.readTree(body).get("externalOrderId").asString();

        doAnswer(inv -> confirmed(inv.getArgument(0), 8L)).when(middleware).sendOrder(any());
        mvc.perform(post("/mock/orders/" + id + "/retry"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));
        verify(middleware, times(2)).sendOrder(argThat(r -> r.externalOrderId().equals(id)));
    }
}
