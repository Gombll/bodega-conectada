package pe.sie.inventory.pos.sync;

import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import pe.sie.inventory.events.EventAck;
import pe.sie.inventory.events.InventoryChangedEvent;
import pe.sie.inventory.pos.security.JwtService;

/** Transporte HTTP (perfil dev) hacia el middleware. En prod se reemplazaría por RabbitMQ. */
@Component
public class MiddlewareClient {

    private final RestClient restClient;
    private final JwtService jwtService;

    public MiddlewareClient(RestClient.Builder builder, JwtService jwtService,
                            @Value("${app.middleware.base-url}") String baseUrl) {
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build());
        factory.setReadTimeout(Duration.ofSeconds(5));
        this.restClient = builder.baseUrl(baseUrl).requestFactory(factory).build();
        this.jwtService = jwtService;
    }

    public EventAck send(InventoryChangedEvent event) {
        return restClient.post()
                .uri("/integration/events")
                .header("Authorization", "Bearer " + jwtService.issueServiceToken("pos-api"))
                .body(event)
                .retrieve()
                .body(EventAck.class);
    }
}
