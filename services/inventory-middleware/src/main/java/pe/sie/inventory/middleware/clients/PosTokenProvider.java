package pe.sie.inventory.middleware.clients;

import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import pe.sie.inventory.middleware.config.HttpClients;

/** Obtiene y cachea el JWT del usuario técnico SISTEMA_EXTERNO (credenciales desde variables de entorno). */
@Component
public class PosTokenProvider {

    record LoginRequest(String username, String password) {}
    record TokenResponse(String accessToken, Instant expiresAt) {}

    private final RestClient restClient;
    private final String username;
    private final String password;
    private volatile TokenResponse cached;

    public PosTokenProvider(RestClient.Builder builder, @Value("${app.pos.base-url}") String baseUrl,
                            @Value("${app.pos.username}") String username, @Value("${app.pos.password}") String password) {
        this.restClient = builder.clone().baseUrl(baseUrl).requestFactory(HttpClients.withTimeouts()).build();
        this.username = username;
        this.password = password;
    }

    public synchronized String token() {
        TokenResponse t = cached;
        if (t == null || t.expiresAt().isBefore(Instant.now().plusSeconds(60))) {
            if (password == null || password.isBlank()) {
                throw new IllegalStateException("SYSTEM_PASSWORD no configurado");
            }
            t = restClient.post().uri("/api/auth/login").body(new LoginRequest(username, password))
                    .retrieve().body(TokenResponse.class);
            cached = t;
        }
        return t.accessToken();
    }

    public void invalidate() {
        cached = null;
    }
}
