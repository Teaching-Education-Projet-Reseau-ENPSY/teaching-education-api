package com.yowyob.teachingeducation.catalogue;

import com.yowyob.teachingeducation.shared.web.ContrainteUnicite;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Codes d'erreur propres aux contraintes d'unicité du catalogue. Les noms sont ceux du changelog
 * {@code catalogue-001-schema} : sans cette déclaration, le client recevrait le code générique
 * {@code DEJA_EXISTANT}. Elles couvrent les requêtes SIMULTANÉES (le contrôle préalable du domaine
 * couvre le cas courant).
 */
@Configuration
public class CatalogueConfiguration {

    @Bean
    ContrainteUnicite numeroDeVersionUnique() {
        return new ContrainteUnicite("uk_catalogue_version_numero", "VERSION_DEJA_CREEE",
                "Cette version du cours existe déjà : rechargez le cours.");
    }

    @Bean
    ContrainteUnicite uneSeuleVersionPubliee() {
        return new ContrainteUnicite("ux_catalogue_version_publiee", "PUBLICATION_CONCURRENTE",
                "Une autre version de ce cours vient d'être publiée : rechargez le cours.");
    }

    @Bean
    ContrainteUnicite uneSeuleVersionOuverte() {
        return new ContrainteUnicite("ux_catalogue_version_ouverte", "VERSION_DEJA_EN_COURS",
                "Une version de ce cours est déjà en cours d'édition ou de revue.");
    }

    @Bean
    ContrainteUnicite uniteUniqueParVersion() {
        return new ContrainteUnicite("uk_catalogue_unite_version", "MODIFICATION_CONCURRENTE",
                "Le cours vient d'être modifié par une autre requête : rechargez-le et recommencez.");
    }

    @Bean
    ContrainteUnicite unSeulDocumentValide() {
        return new ContrainteUnicite("ux_certification_document_valide", "DOCUMENT_DEJA_DELIVRE",
                "Ce titulaire a déjà ce document, valide, pour cette version du cours.");
    }

    @Bean
    ContrainteUnicite codeDeDocumentUnique() {
        return new ContrainteUnicite("uk_certification_document_code", "MODIFICATION_CONCURRENTE",
                "Collision de code (improbable) : recommencez la délivrance.");
    }

    @Bean
    ContrainteUnicite uneRegleParVersion() {
        return new ContrainteUnicite("uk_certification_regle", "MODIFICATION_CONCURRENTE",
                "La règle vient d'être définie par une autre requête : rechargez-la.");
    }

    @Bean
    ContrainteUnicite uneSeuleDemandeDeReconnaissance() {
        return new ContrainteUnicite("ux_catalogue_reconnaissance_attente", "RECONNAISSANCE_EN_ATTENTE",
                "Une demande de reconnaissance de ce cours attend déjà sa décision.");
    }

    @Bean
    ContrainteUnicite sectionUniqueParOrdre() {
        return new ContrainteUnicite("uk_catalogue_section_ordre", "MODIFICATION_CONCURRENTE",
                "Le cours vient d'être modifié par une autre requête : rechargez-le et recommencez.");
    }

    @Bean
    ContrainteUnicite uniteUniqueParOrdre() {
        return new ContrainteUnicite("uk_catalogue_unite_ordre", "MODIFICATION_CONCURRENTE",
                "Le cours vient d'être modifié par une autre requête : rechargez-le et recommencez.");
    }

    @Bean
    ContrainteUnicite unCoFormateurActifParCours() {
        return new ContrainteUnicite("ux_catalogue_attribution_active", "CO_FORMATEUR_DEJA_ATTRIBUE",
                "Ce co-formateur a déjà une attribution active sur ce cours.");
    }
}
