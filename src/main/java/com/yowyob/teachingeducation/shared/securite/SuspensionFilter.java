package com.yowyob.teachingeducation.shared.securite;

import com.yowyob.teachingeducation.shared.web.CorrelationIdFilter;
import com.yowyob.teachingeducation.shared.web.ErreurApi;
import java.nio.charset.StandardCharsets;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/**
 * CU51 : un utilisateur suspendu ne peut plus appeler l'API (403 COMPTE_SUSPENDU).
 */
@Component
@Order(Ordered.LOWEST_PRECEDENCE - 20)
public class SuspensionFilter implements WebFilter {

    private final ConsultationSuspensionsPort suspensions;

    public SuspensionFilter(ConsultationSuspensionsPort suspensions) {
        this.suspensions = suspensions;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String chemin = exchange.getRequest().getPath().value();
        if (estPublic(chemin)) {
            return chain.filter(exchange);
        }
        return ReactiveSecurityContextHolder.getContext()
                .map(SecurityContext::getAuthentication)
                .filter(Authentication::isAuthenticated)
                .filter(JwtAuthenticationToken.class::isInstance)
                .map(auth -> ((JwtAuthenticationToken) auth).getToken().getSubject())
                .flatMap(suspensions::estActivementSuspendu)
                .defaultIfEmpty(false)
                .flatMap(suspendu -> Boolean.TRUE.equals(suspendu) ? refuser(exchange) : chain.filter(exchange));
    }

    private static boolean estPublic(String chemin) {
        return chemin.startsWith("/api/public/")
                || chemin.startsWith("/actuator/")
                || chemin.startsWith("/v3/api-docs")
                || chemin.startsWith("/swagger-ui")
                || chemin.startsWith("/webjars/");
    }

    private static Mono<Void> refuser(ServerWebExchange exchange) {
        ServerHttpResponse reponse = exchange.getResponse();
        if (reponse.isCommitted()) {
            return Mono.empty();
        }
        reponse.setStatusCode(HttpStatus.FORBIDDEN);
        reponse.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        String json = ErreurApi.de(HttpStatus.FORBIDDEN, "COMPTE_SUSPENDU", "Votre compte est suspendu.", null,
                exchange.getRequest().getPath().value(), CorrelationIdFilter.de(exchange)).enJson();
        DataBuffer corps = reponse.bufferFactory().wrap(json.getBytes(StandardCharsets.UTF_8));
        return reponse.writeWith(Mono.just(corps));
    }
}
