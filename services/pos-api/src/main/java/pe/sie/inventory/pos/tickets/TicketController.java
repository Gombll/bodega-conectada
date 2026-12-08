package pe.sie.inventory.pos.tickets;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import pe.sie.inventory.pos.security.MerchantAccessGuard;

@RestController
@RequestMapping("/api/tickets")
@Tag(name = "Ventas", description = "RF09, RF12: historial de ventas del mostrador y pedidos de la app, con su detalle")
public class TicketController {

    private final TicketService ticketService;
    private final MerchantAccessGuard guard;

    public TicketController(TicketService ticketService, MerchantAccessGuard guard) {
        this.ticketService = ticketService;
        this.guard = guard;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN_COMERCIO','ADMIN_GENERAL','OPERADOR_TECNICO')")
    @Operation(summary = "Ventas y pedidos de un día",
            description = "Une ventas presenciales y pedidos digitales con el nombre de cada producto, el vendedor y el "
                    + "stock antes/después de cada línea. Los pedidos rechazados aparecen sin movimiento de stock.")
    public TicketService.TicketsResponse list(
            @RequestParam(required = false) Long merchantId,
            @Parameter(description = "Día en hora de Lima (AAAA-MM-DD); por defecto hoy")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @Parameter(description = "STORE = mostrador, APP = app de delivery; vacío = ambos")
            @RequestParam(required = false) TicketService.Channel channel) {
        LocalDate day = date != null ? date : LocalDate.now(TicketService.LIMA);
        return ticketService.day(guard.resolve(merchantId), day, channel);
    }
}
