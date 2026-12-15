package com.yowyob.teachingeducation.comptes;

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
public record ComptesProperties(@DefaultValue Politique politique) {

    public record Politique(@DefaultValue("2026-12") String version,
            @DefaultValue("2026-12-01") LocalDate enVigueurDepuis) {
    }
}
