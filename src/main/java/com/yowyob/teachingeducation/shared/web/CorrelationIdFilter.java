package com.yowyob.teachingeducation.shared.web;

import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/**
 * Identifiant de corrélation de chaque requête (RNF-14).
 *
 * Repris de l'en-tête X-Correlation-Id s'il est fourni et sûr (le frontend peut ainsi relier ses
 * propres journaux), sinon généré. Il est renvoyé dans la réponse, placé dans le contexte Reactor
 * (journaux, appels au Kernel, corps d'erreur) et recopié vers le Kernel.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class CorrelationIdFilter implements WebFilter {

    public static final String EN_TETE = "X-Correlation-Id";
    /** Clé dans le contexte Reactor et dans le MDC des journaux. */
    public static final String CLE_CONTEXTE = "correlationId";

    private static final Pattern FORMAT_SUR = Pattern.compile("[A-Za-z0-9._-]{8,64}");

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String recu = exchange.getRequest().getHeaders().getFirst(EN_TETE);
        String id = recu != null && FORMAT_SUR.matcher(recu).matches() ? recu : UUID.randomUUID().toString();
        exchange.getResponse().getHeaders().set(EN_TETE, id);
        exchange.getAttributes().put(CLE_CONTEXTE, id);
        // La propagation automatique du contexte (JournalisationConfiguration) recopie cette valeur
        // dans le MDC sur chaque thread qui traite la requête : %X{correlationId} dans les journaux.
        return chain.filter(exchange).contextWrite(contexte -> contexte.put(CLE_CONTEXTE, id));
    }

    /** Identifiant de la requête, pour les endroits qui n'ont que l'échange (gestion des erreurs). */
    public static String de(ServerWebExchange exchange) {
        Object id = exchange == null ? null : exchange.getAttribute(CLE_CONTEXTE);
        return id == null ? null : id.toString();
    }
}
