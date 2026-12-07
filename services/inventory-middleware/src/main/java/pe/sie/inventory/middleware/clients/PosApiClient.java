package pe.sie.inventory.middleware.clients;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import pe.sie.inventory.events.DigitalOrderRequest;
import pe.sie.inventory.events.DigitalOrderResponse;
import pe.sie.inventory.events.SyncResult;
import pe.sie.inventory.middleware.config.HttpClients;

@Component
public class PosApiClient {

    private final RestClient restClient;
    private final PosTokenProvider tokens;

    public PosApiClient(RestClient.Builder builder, @Value("${app.pos.base-url}") String baseUrl,
                        PosTokenProvider tokens) {
        this.restClient = builder.clone().baseUrl(baseUrl).requestFactory(HttpClients.withTimeouts()).build();
        this.tokens = tokens;
    }

    public void reportResult(SyncResult result) {
        withToken(() -> restClient.post().uri("/internal/sync-events/{id}/result", result.eventId())
                .header("Authorization", "Bearer " + tokens.token())
                .body(result).retrieve().toBodilessEntity());
    }

    public DigitalOrderResponse createOrder(DigitalOrderRequest request) {
        return withToken(() -> restClient.post().uri("/api/orders")
                .header("Authorization", "Bearer " + tokens.token())
                .header("Idempotency-Key", request.externalOrderId())
                .body(request).retrieve().body(DigitalOrderResponse.class));
    }

    /** Si el token caducó o se rotó el secreto, se renueva una vez. */
    private <T> T withToken(java.util.function.Supplier<T> call) {
        try {
            return call.get();
        } catch (HttpClientErrorException.Unauthorized ex) {
            tokens.invalidate();
            return call.get();
        }
    }

}
