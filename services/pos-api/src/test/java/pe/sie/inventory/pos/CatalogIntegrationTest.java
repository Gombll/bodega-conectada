package pe.sie.inventory.pos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.Map;
import org.junit.jupiter.api.Test;

class CatalogIntegrationTest extends IntegrationTestSupport {

    @Test
    void cp03_registrarProducto_seAlmacenaConStockInicialYMovimiento() throws Exception {
        String token = login("admin.bodega");
        long id = createProduct(token, BODEGA, 12);
        mvc.perform(auth(get("/api/products/" + id), token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.merchantId").value(BODEGA))
                .andExpect(jsonPath("$.stock").value(12))
                .andExpect(jsonPath("$.currency").value("PEN"));
        mvc.perform(auth(get("/api/inventory/movements").param("productId", String.valueOf(id)), token))
                .andExpect(jsonPath("$.content[0].type").value("IN"))
                .andExpect(jsonPath("$.content[0].quantityAfter").value(12));
    }

    @Test
    void skuDuplicado_409_yValidacion_400() throws Exception {
        String token = login("admin.bodega");
        long id = createProduct(token, BODEGA, 1);
        String sku = skuOf(token, id);
        mvc.perform(jsonBody(post("/api/products"), token, Map.of("sku", sku, "name", "Otro", "price", "1.00")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SKU_EXISTS"));
        mvc.perform(jsonBody(post("/api/products"), token, Map.of("sku", "OK-1", "name", "", "price", "-1")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.name").exists())
                .andExpect(jsonPath("$.errors.price").exists());
    }

    @Test
    void cp11_accesoAOtroComercio_denegado() throws Exception {
        String bodega = login("admin.bodega");
        String sol = login("admin.sol");
        long productoBodega = createProduct(bodega, BODEGA, 5);

        mvc.perform(auth(get("/api/products/" + productoBodega), sol)).andExpect(status().isForbidden());
        mvc.perform(auth(get("/api/inventory").param("merchantId", String.valueOf(BODEGA)), sol))
                .andExpect(status().isForbidden());
        mvc.perform(jsonBody(put("/api/products/" + productoBodega), sol,
                        Map.of("name", "hack", "price", "0.10", "lowStockThreshold", 1)))
                .andExpect(status().isForbidden());
        mvc.perform(jsonBody(post("/api/inventory/movements"), sol,
                        Map.of("productId", productoBodega, "type", "OUT", "quantity", 1)))
                .andExpect(status().isForbidden());
        // sin merchantId, el listado se limita a su propio comercio
        var list = read(mvc.perform(auth(get("/api/products"), sol)).andReturn());
        list.get("content").forEach(p -> assertThat(p.get("merchantId").asLong()).isEqualTo(MINIMARKET));
    }

    @Test
    void desactivarProducto_loOcultaDelListadoYGeneraEvento() throws Exception {
        String token = login("admin.bodega");
        long id = createProduct(token, BODEGA, 2);
        mvc.perform(auth(delete("/api/products/" + id), token)).andExpect(status().isNoContent());
        mvc.perform(auth(get("/api/products/" + id), token)).andExpect(jsonPath("$.active").value(false));
        String sku = skuOf(token, id);
        var events = read(mvc.perform(auth(get("/api/sync/events"), token)).andReturn()).get("content");
        long forSku = 0;
        for (var e : events) if (sku.equals(e.get("sku").asString())) forSku++;
        assertThat(forSku).isEqualTo(2); // alta con stock + desactivación
    }

    @Test
    void adminGeneralGestionaComerciosYUsuarios() throws Exception {
        String admin = login("admin");
        var m = read(mvc.perform(jsonBody(post("/api/merchants"), admin,
                        Map.of("name", "Bodega Nueva", "ruc", "20111111111")))
                .andExpect(status().isCreated()).andReturn());
        long merchantId = m.get("id").asLong();
        mvc.perform(jsonBody(post("/api/users"), admin, Map.of("username", "vend.nueva", "password", "Secreta123",
                        "fullName", "Vendedora", "merchantId", merchantId, "roles", java.util.List.of("VENDEDOR"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.merchantId").value(merchantId));
        // un admin de comercio no puede crear administradores generales
        String bodega = login("admin.bodega");
        mvc.perform(jsonBody(post("/api/users"), bodega, Map.of("username", "malo", "password", "Secreta123",
                        "fullName", "X", "roles", java.util.List.of("ADMIN_GENERAL"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminDeComercioListaSoloSuEquipo() throws Exception {
        String bodega = login("admin.bodega");
        mvc.perform(get("/api/users").param("merchantId", "1").header("Authorization", "Bearer " + bodega))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].username").value(org.hamcrest.Matchers.hasItems("admin.bodega", "vendedor")))
                .andExpect(jsonPath("$.content[*].merchantId").value(org.hamcrest.Matchers.everyItem(org.hamcrest.Matchers.is(1))));
        // aunque pida otro comercio, solo ve el suyo
        mvc.perform(get("/api/users").param("merchantId", "2").header("Authorization", "Bearer " + bodega))
                .andExpect(status().isForbidden());
    }
}
