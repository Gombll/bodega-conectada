package pe.sie.inventory.pos.sync;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.relay")
public record RelayProperties(boolean enabled, long intervalMs, int batchSize, long baseBackoffSeconds,
                              long maxBackoffSeconds, long sentTimeoutSeconds) {}
