package pe.sie.inventory.middleware.config;

import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.http.client.JdkClientHttpRequestFactory;

public final class HttpClients {
    private HttpClients() {}

    /** Timeouts cortos: un destino caído no debe bloquear al worker. */
    public static JdkClientHttpRequestFactory withTimeouts() {
        JdkClientHttpRequestFactory f = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build());
        f.setReadTimeout(Duration.ofSeconds(5));
        return f;
    }
}
