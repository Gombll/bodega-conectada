package pe.sie.inventory.middleware.clients;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import pe.sie.inventory.events.CatalogItemUpdate;
import pe.sie.inventory.middleware.config.HttpClients;

/** Cliente del simulador Rappi (en la vida real sería la API del partner, que no es pública). */
@Component
public class RappiClient {

    private final RestClient restClient;
    private final PosTokenProvider tokens;

    public RappiClient(RestClient.Builder builder, @Value("${app.rappi.base-url}") String baseUrl,
                       PosTokenProvider tokens) {
        this.restClient = builder.clone().baseUrl(baseUrl).requestFactory(HttpClients.withTimeouts()).build();
        this.tokens = tokens;
    }

    public void upsertCatalogItem(Long merchantId, String sku, CatalogItemUpdate update) {
        restClient.put().uri("/mock/catalog/{merchantId}/{sku}", merchantId, sku)
                .header("Authorization", "Bearer " + tokens.token())
                .body(update).retrieve().toBodilessEntity();
    }
}
