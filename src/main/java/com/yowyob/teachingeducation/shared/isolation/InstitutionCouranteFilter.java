package com.yowyob.teachingeducation.shared.isolation;

import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/**
 * Lit l'institution dans laquelle l'utilisateur agit (en-tête {@value #EN_TETE}) et la place dans le
 * contexte de la requête.
 *
 * <p>Cette valeur vient du navigateur : elle n'est qu'une DEMANDE. Elle n'est jamais utilisée
 * telle quelle ; {@code ContexteRequete.institution()} vérifie d'abord que l'utilisateur est bien
 * membre de cette institution, et avec quels rôles.
 */
@Component
public class InstitutionCouranteFilter implements WebFilter {

    public static final String EN_TETE = "X-Institution-Id";
    public static final String CLE_CONTEXTE = "institutionDemandee";

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String valeur = exchange.getRequest().getHeaders().getFirst(EN_TETE);
        if (valeur == null || valeur.isBlank()) {
            return chain.filter(exchange);
        }
        return chain.filter(exchange).contextWrite(contexte -> contexte.put(CLE_CONTEXTE, valeur.trim()));
    }
}
