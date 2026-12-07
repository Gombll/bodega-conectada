package pe.sie.inventory.middleware.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.worker")
public record WorkerProperties(boolean enabled, long intervalMs, int batchSize, long baseBackoffSeconds,
                               long maxBackoffSeconds, int maxAttempts) {}
