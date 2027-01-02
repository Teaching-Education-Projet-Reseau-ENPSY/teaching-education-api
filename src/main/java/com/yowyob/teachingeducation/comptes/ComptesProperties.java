package com.yowyob.teachingeducation.comptes;

import java.time.Duration;
import java.time.LocalDate;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.util.unit.DataSize;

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
     * @param secret         clé de signature des liens de téléchargement provisoires, 32 octets au
     *                       moins. Obligatoire hors des profils local, dev et test : l'application
     *                       refuse de démarrer sans elle. Dans ces profils seulement, vide, une clé
     *                       aléatoire est tirée au démarrage (les liens ne survivent pas à un
     *                       redémarrage et ne valent que pour l'instance qui les a délivrés)
     * @param tailleMax      taille maximale d'une archive, gardée en base en attendant le stockage
     *                       de fichiers de M9 ; au-delà, l'export passe à ECHEC
     */
    public record Exports(@DefaultValue("P7D") Duration conservation,
            @DefaultValue("PT30M") Duration preparationMax,
            @DefaultValue("") String secret,
            @DefaultValue("10MB") DataSize tailleMax) {
    }
}
