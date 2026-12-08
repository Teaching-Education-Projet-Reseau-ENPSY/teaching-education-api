package com.yowyob.teachingeducation.shared.securite;

import com.yowyob.teachingeducation.shared.web.CorrelationIdFilter;
import com.yowyob.teachingeducation.shared.web.ErreurApi;
import java.nio.charset.StandardCharsets;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.security.web.server.ServerAuthenticationEntryPoint;
import org.springframework.security.web.server.authorization.ServerAccessDeniedHandler;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * Refus de la couche de sécurité (401, 403) au même format que les autres erreurs de l'API.
 */
final class ReponsesSecurite {

    private ReponsesSecurite() {
    }

    static ServerAuthenticationEntryPoint nonAuthentifie() {
        return (exchange, erreur) -> ecrire(exchange, HttpStatus.UNAUTHORIZED, "NON_AUTHENTIFIE",
                "Jeton absent, expiré ou invalide : reconnectez-vous.");
    }

    static ServerAccessDeniedHandler accesRefuse() {
        return (exchange, erreur) -> ecrire(exchange, HttpStatus.FORBIDDEN, "ACCES_REFUSE",
                "Vous n'avez pas accès à cette ressource.");
    }

    private static Mono<Void> ecrire(ServerWebExchange exchange, HttpStatus statut, String code, String message) {
        ServerHttpResponse reponse = exchange.getResponse();
        if (reponse.isCommitted()) {
            return Mono.empty();
        }
        reponse.setStatusCode(statut);
        reponse.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        if (statut == HttpStatus.UNAUTHORIZED) {
            reponse.getHeaders().set("WWW-Authenticate", "Bearer");
        }
        String json = ErreurApi.de(statut, code, message, null, exchange.getRequest().getPath().value(),
                CorrelationIdFilter.de(exchange)).enJson();
        DataBuffer corps = reponse.bufferFactory().wrap(json.getBytes(StandardCharsets.UTF_8));
        return reponse.writeWith(Mono.just(corps));
    }
}
