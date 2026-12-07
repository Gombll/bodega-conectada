package pe.sie.inventory.rappimock.config;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/mock/admin")
@Tag(name = "Control del simulador")
public class AdminController {

    private static final Logger log = LoggerFactory.getLogger(AdminController.class);

    public record OutageState(boolean enabled) {}

    private final OutageSwitch outage;

    public AdminController(OutageSwitch outage) {
        this.outage = outage;
    }

    @GetMapping("/outage")
    public OutageState get() {
        return new OutageState(outage.isDown());
    }

    @PostMapping("/outage")
    @Operation(summary = "Activar/desactivar una caída simulada (las actualizaciones de catálogo responden 503)")
    public OutageState set(@RequestBody OutageState state) {
        outage.set(state.enabled());
        log.warn("Caída simulada {}", state.enabled() ? "ACTIVADA" : "desactivada");
        return get();
    }
}
