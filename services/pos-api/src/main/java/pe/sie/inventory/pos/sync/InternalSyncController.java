package pe.sie.inventory.pos.sync;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import pe.sie.inventory.events.SyncResult;
import pe.sie.inventory.pos.common.ApiException;

/** Endpoints máquina a máquina (solo SISTEMA_EXTERNO, ver SecurityConfig). */
@RestController
@RequestMapping("/internal/sync-events")
@Tag(name = "Interno", description = "Callbacks del middleware")
public class InternalSyncController {

    private final SyncService syncService;

    public InternalSyncController(SyncService syncService) {
        this.syncService = syncService;
    }

    @PostMapping("/{id}/result")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Resultado de la sincronización informado por el middleware")
    public void result(@PathVariable UUID id, @RequestBody SyncResult result) {
        if (result == null || !id.equals(result.eventId())) {
            throw ApiException.badRequest("EVENT_ID_MISMATCH", "eventId del cuerpo no coincide con la ruta");
        }
        syncService.handleResult(id, result);
    }
}
