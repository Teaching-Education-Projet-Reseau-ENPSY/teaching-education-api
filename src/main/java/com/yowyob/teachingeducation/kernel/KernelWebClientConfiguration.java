package com.yowyob.teachingeducation.kernel;

import com.yowyob.teachingeducation.shared.web.CorrelationIdFilter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ExchangeFilterFunction;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

/**
 * WebClient partagé par tous les clients du Kernel.
 *
 * Il porte l'identité de l'application (X-Client-Id, X-Api-Key, X-Tenant-Id) et recopie
 * l'identifiant de corrélation de la requête en cours (X-Correlation-Id), pour suivre une action de
 * bout en bout jusque dans le Kernel (RNF-14).
 */
@Configuration
public class KernelWebClientConfiguration {

    private static final Logger LOGGER = LoggerFactory.getLogger(KernelWebClientConfiguration.class);

    @Bean
    WebClient kernelWebClient(KernelClientProperties properties) {
        if (!properties.cleConfiguree()) {
            LOGGER.warn("KERNEL_API_KEY n'est pas renseignée : les appels au Kernel seront refusés.");
        }
        WebClient.Builder builder = WebClient.builder()
                .baseUrl(properties.baseUrl())
                .defaultHeader("X-Client-Id", properties.clientId())
                .defaultHeader("X-Tenant-Id", properties.tenantId())
                .defaultHeader(HttpHeaders.ACCEPT, "application/json")
                .filter(propagerCorrelation());
        if (properties.cleConfiguree()) {
            builder.defaultHeader("X-Api-Key", properties.apiKey());
        }
        return builder.build();
    }

    static ExchangeFilterFunction propagerCorrelation() {
        return (requete, suivant) -> Mono.deferContextual(contexte -> {
            if (!contexte.hasKey(CorrelationIdFilter.CLE_CONTEXTE)) {
                return suivant.exchange(requete);
            }
            String id = contexte.get(CorrelationIdFilter.CLE_CONTEXTE);
            return suivant.exchange(ClientRequest.from(requete)
                    .header(CorrelationIdFilter.EN_TETE, id)
                    .build());
        });
    }
}
