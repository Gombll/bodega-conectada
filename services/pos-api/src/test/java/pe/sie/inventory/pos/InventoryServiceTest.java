package pe.sie.inventory.pos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pe.sie.inventory.events.InventoryChangedEvent;
import pe.sie.inventory.pos.audit.AuditService;
import pe.sie.inventory.pos.catalog.Product;
import pe.sie.inventory.pos.common.ApiException;
import pe.sie.inventory.pos.inventory.*;
import pe.sie.inventory.pos.security.CurrentUser;
import pe.sie.inventory.pos.sync.OutboxService;

/** Prueba unitaria (Mockito) de las reglas de stock, sin base de datos. */
@ExtendWith(MockitoExtension.class)
class InventoryServiceTest {

    @Mock InventoryRepository inventoryRepository;
    @Mock InventoryMovementRepository movementRepository;
    @Mock OutboxService outboxService;
    @Mock AuditService auditService;
    @Mock CurrentUser currentUser;

    InventoryService service;
    Inventory inventory;

    @BeforeEach
    void setUp() {
        service = new InventoryService(inventoryRepository, movementRepository, outboxService, auditService, currentUser);
        Product product = new Product(1L, null, "SKU-1", "Producto", null, new BigDecimal("1.00"), 5);
        inventory = new Inventory(product, 20);
        when(inventoryRepository.lockByProductId(7L)).thenReturn(Optional.of(inventory));
    }

    @Test
    void salidaValida_descuenta_registraMovimiento_yPublicaEvento() {
        when(currentUser.username()).thenReturn("vendedor");
        when(movementRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        InventoryMovement m = service.apply(7L, MovementType.OUT, 3, "Venta", "SALE", 1L);

        assertThat(inventory.getQuantity()).isEqualTo(17);
        assertThat(m.getQuantity()).isEqualTo(-3);
        assertThat(m.getQuantityBefore()).isEqualTo(20);
        assertThat(m.getQuantityAfter()).isEqualTo(17);
        verify(outboxService).enqueue(eq(InventoryChangedEvent.STOCK_CHANGED), eq(inventory));
        verify(auditService).log(eq(1L), eq("STOCK_OUT"), eq("inventory"), eq(7L), any());
    }

    @Test
    void salidaMayorAlStock_lanzaErrorYNoPersisteNada() {
        assertThatThrownBy(() -> service.apply(7L, MovementType.OUT, 21, "Venta", "SALE", 1L))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("Stock insuficiente");
        assertThat(inventory.getQuantity()).isEqualTo(20);
        verifyNoInteractions(movementRepository, outboxService, auditService);
    }

    @Test
    void ajusteFijaCantidadAbsoluta() {
        when(currentUser.username()).thenReturn("admin");
        when(movementRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        InventoryMovement m = service.apply(7L, MovementType.ADJUSTMENT, 0, "Merma", "MANUAL", null);
        assertThat(inventory.getQuantity()).isZero();
        assertThat(m.getQuantity()).isEqualTo(-20);
    }

    @Test
    void cantidadNoPositiva_paraEntradaOSalida_esInvalida() {
        reset(inventoryRepository);
        assertThatThrownBy(() -> service.apply(7L, MovementType.IN, 0, null, null, null))
                .isInstanceOf(ApiException.class);
        verifyNoInteractions(inventoryRepository);
    }
}
