package com.yowyob.teachingeducation.shared.securite;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Réglages de la validation des jetons (préfixe {@code teaching.securite}).
 *
 * @param jwksUri         clés publiques du Kernel ({@code /.well-known/jwks.json})
 * @param emetteur        émetteur attendu des jetons (claim {@code iss}, « kernel-core »)
 * @param verifierTenant  refuser un jeton émis pour un autre espace de travail (claim
 *                        {@code tenantId}) ; à laisser actif hors des tests
 * @param originesCors    origines autorisées à appeler l'API depuis un navigateur (développement
 *                        local du frontend) ; vide en production, où le frontend est servi sur le
 *                        même domaine
 */
@ConfigurationProperties(prefix = "teaching.securite")
public record SecuriteProperties(String jwksUri, String emetteur, boolean verifierTenant, List<String> originesCors) {

    public SecuriteProperties {
        originesCors = originesCors == null ? List.of() : originesCors.stream().filter(o -> !o.isBlank()).toList();
    }
}
