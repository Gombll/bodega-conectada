package pe.sie.inventory.middleware.events;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

@Configuration
@EnableScheduling
@ConditionalOnProperty(prefix = "app.worker", name = "enabled", havingValue = "true")
public class WorkerScheduler {

    private final SyncWorker worker;

    public WorkerScheduler(SyncWorker worker) {
        this.worker = worker;
    }

    @Scheduled(fixedDelayString = "${app.worker.interval-ms}", initialDelay = 2000)
    public void tick() {
        worker.runOnce();
    }
}
