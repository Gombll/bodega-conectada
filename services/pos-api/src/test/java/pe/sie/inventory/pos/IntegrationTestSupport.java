package pe.sie.inventory.pos;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Base de pruebas de integración: contexto completo + H2 en memoria + datos demo (contraseña test-pass). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public abstract class IntegrationTestSupport {

    protected static final String PASS = "test-pass";
    /** IDs que crea el DataSeeder en una base vacía. */
    protected static final long BODEGA = 1L;
    protected static final long MINIMARKET = 2L;

    @Autowired protected MockMvc mvc;
    @Autowired protected ObjectMapper json;

    protected String login(String username) throws Exception {
        String password = "sistema".equals(username) ? "test-system-pass" : PASS;
        MvcResult r = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk()).andReturn();
        return json.readTree(r.getResponse().getContentAsString()).get("accessToken").asString();
    }

    protected MockHttpServletRequestBuilder auth(MockHttpServletRequestBuilder b, String token) {
        return b.header("Authorization", "Bearer " + token);
    }

    protected MockHttpServletRequestBuilder jsonBody(MockHttpServletRequestBuilder b, String token, Object body) {
        return auth(b, token).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
    }

    protected JsonNode read(MvcResult r) throws Exception {
        return json.readTree(r.getResponse().getContentAsString());
    }

    /** Crea un producto aislado para la prueba y devuelve su id. */
    protected long createProduct(String token, long merchantId, int stock) throws Exception {
        String sku = "T-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        var body = java.util.Map.of("merchantId", merchantId, "sku", sku, "name", "Producto " + sku,
                "price", "2.50", "initialStock", stock, "lowStockThreshold", 3);
        MvcResult r = mvc.perform(jsonBody(post("/api/products"), token, body))
                .andExpect(status().isCreated()).andReturn();
        return read(r).get("id").asLong();
    }

    protected String skuOf(String token, long productId) throws Exception {
        return read(mvc.perform(auth(get("/api/products/" + productId), token)).andReturn()).get("sku").asString();
    }

    protected int stockOf(String token, long productId) throws Exception {
        return read(mvc.perform(auth(get("/api/products/" + productId), token)).andReturn()).get("stock").asInt();
    }
}
