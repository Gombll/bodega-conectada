package pe.sie.inventory.pos.sync;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/** Activa el relay periódico (desactivado en pruebas con app.relay.enabled=false). */
@Configuration
@EnableScheduling
@ConditionalOnProperty(prefix = "app.relay", name = "enabled", havingValue = "true")
public class OutboxScheduler {

    private final OutboxRelay relay;

    public OutboxScheduler(OutboxRelay relay) {
        this.relay = relay;
    }

    @Scheduled(fixedDelayString = "${app.relay.interval-ms}", initialDelay = 3000)
    public void tick() {
        relay.runOnce();
    }
}
