package pe.sie.inventory.rappimock.config;

import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.stereotype.Component;

/** Interruptor para simular que la API de Rappi está caída (CP09 / simulación del §8). */
@Component
public class OutageSwitch {
    private final AtomicBoolean down = new AtomicBoolean(false);

    public boolean isDown() { return down.get(); }
    public void set(boolean value) { down.set(value); }
}
