package com.yowyob.teachingeducation.comptes;

import com.yowyob.teachingeducation.comptes.domain.PolitiqueConfidentialite;
import com.yowyob.teachingeducation.shared.web.ContrainteUnicite;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(ComptesProperties.class)
class ComptesConfiguration {

    /** Nom de la contrainte dans db/changelog/comptes/changelog.yaml. */
    static final String CONSENTEMENT_UNIQUE = "uk_comptes_consentement_version";

    @Bean
    PolitiqueConfidentialite politiqueEnVigueur(ComptesProperties proprietes) {
        return new PolitiqueConfidentialite(proprietes.politique().version(), proprietes.politique().enVigueurDepuis());
    }

    /**
     * Un seul consentement par utilisateur, document et version. Le dépôt absorbe le doublon d'un
     * second POST simultané (réponse 200, contrat) ; cette déclaration couvre tout autre chemin.
     */
    @Bean
    ContrainteUnicite consentementUnique() {
        return new ContrainteUnicite(CONSENTEMENT_UNIQUE, "CONSENTEMENT_DEJA_ENREGISTRE",
                "Vous avez déjà accepté cette version de la politique.");
    }
}
