package pe.sie.inventory.events;

import java.math.BigDecimal;

/** Payload middleware -> simulador Rappi para actualizar un ítem del catálogo. */
public record CatalogItemUpdate(String name, BigDecimal price, int stock, boolean active, long stockVersion) {}
