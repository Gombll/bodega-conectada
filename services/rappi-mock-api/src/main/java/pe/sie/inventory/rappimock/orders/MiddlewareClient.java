package pe.sie.inventory.rappimock.orders;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import pe.sie.inventory.events.DigitalOrderRequest;
import pe.sie.inventory.events.DigitalOrderResponse;
import pe.sie.inventory.rappimock.config.HttpClients;

@Component
public class MiddlewareClient {

    private final RestClient restClient;
    private final PosTokenProvider tokens;

    public MiddlewareClient(RestClient.Builder builder, @Value("${app.middleware.base-url}") String baseUrl,
                            PosTokenProvider tokens) {
        this.restClient = builder.clone().baseUrl(baseUrl).requestFactory(HttpClients.withTimeouts()).build();
        this.tokens = tokens;
    }

    public DigitalOrderResponse sendOrder(DigitalOrderRequest request) {
        return restClient.post().uri("/integration/orders")
                .header("Authorization", "Bearer " + tokens.token())
                .header("Idempotency-Key", request.externalOrderId())
                .body(request).retrieve().body(DigitalOrderResponse.class);
    }
}
