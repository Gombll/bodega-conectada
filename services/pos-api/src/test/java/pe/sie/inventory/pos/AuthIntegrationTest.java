package pe.sie.inventory.pos;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class AuthIntegrationTest extends IntegrationTestSupport {

    @Test
    void cp01_loginValido_devuelveTokenConRolYComercio() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"vendedor\",\"password\":\"" + PASS + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.roles[0]").value("VENDEDOR"))
                .andExpect(jsonPath("$.merchantId").value(BODEGA));
    }

    @Test
    void cp02_credencialesIncorrectas_401() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"vendedor\",\"password\":\"incorrecta\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"no-existe\",\"password\":\"x\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void sinToken_401_yTokenAlterado_401() throws Exception {
        mvc.perform(get("/api/products")).andExpect(status().isUnauthorized());
        String token = login("vendedor");
        mvc.perform(get("/api/products").header("Authorization", "Bearer " + token + "x"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void vendedorNoPuedeCrearProductos_403() throws Exception {
        String token = login("vendedor");
        mvc.perform(jsonBody(post("/api/products"), token,
                        java.util.Map.of("sku", "X1", "name", "X", "price", "1.00")))
                .andExpect(status().isForbidden());
    }

    @Test
    void endpointsInternos_soloSistemaExterno() throws Exception {
        String admin = login("admin");
        mvc.perform(jsonBody(post("/internal/sync-events/00000000-0000-0000-0000-000000000000/result"), admin,
                        java.util.Map.of()))
                .andExpect(status().isForbidden());
    }
}
