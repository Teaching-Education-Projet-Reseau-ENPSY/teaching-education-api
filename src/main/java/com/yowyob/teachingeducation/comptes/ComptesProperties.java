package com.yowyob.teachingeducation.comptes;

import java.time.Duration;
import java.time.LocalDate;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Paramètres du module comptes. Publier une nouvelle politique de confidentialité : changer sa
 * version (variables d'environnement TEACHING_COMPTES_POLITIQUE_VERSION et
 * TEACHING_COMPTES_POLITIQUE_EN_VIGUEUR_DEPUIS) ; chaque compte public devra alors l'accepter à
 * nouveau.
 */
@ConfigurationProperties(prefix = "teaching.comptes")
public record ComptesProperties(@DefaultValue Politique politique, @DefaultValue Exports exports) {

    public record Politique(@DefaultValue("2026-12") String version,
            @DefaultValue("2026-12-01") LocalDate enVigueurDepuis) {
    }

    /**
     * Exports des données (CU02).
     *
     * @param conservation   durée pendant laquelle une archive prête reste téléchargeable
     * @param preparationMax au-delà, une préparation est jugée interrompue et passe à ECHEC
     * @param secret         clé de signature des liens de téléchargement provisoires ; vide, une clé
     *                       aléatoire est tirée au démarrage (les liens ne survivent pas à un
     *                       redémarrage et ne valent que pour l'instance qui les a délivrés)
     */
    public record Exports(@DefaultValue("P7D") Duration conservation,
            @DefaultValue("PT30M") Duration preparationMax,
            @DefaultValue("") String secret) {
    }
}
