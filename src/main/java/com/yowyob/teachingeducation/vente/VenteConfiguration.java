package com.yowyob.teachingeducation.vente;

import com.yowyob.teachingeducation.shared.web.ContrainteUnicite;
import com.yowyob.teachingeducation.vente.application.service.HorlogeVente;
import java.time.Clock;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(VenteProperties.class)
class VenteConfiguration {

    /** Noms des contraintes dans db/changelog/vente/changelog.yaml. */
    static final String RESERVATION_UNIQUE = "uk_vente_reservation_cours";
    static final String OFFRE_VERSION_UNIQUE = "pk_vente_offre";

    @Bean
    HorlogeVente horlogeVente() {
        return new HorlogeVente(Clock.systemUTC());
    }

    /** Une seule commande en attente par acheteur et par cours (CU28, 3d). */
    @Bean
    ContrainteUnicite reservationUnique() {
        return new ContrainteUnicite(RESERVATION_UNIQUE, "COMMANDE_EN_COURS",
                "Vous avez déjà une commande en attente de paiement sur un cours de ce panier.");
    }

    @Bean
    ContrainteUnicite versionOffreUnique() {
        return new ContrainteUnicite(OFFRE_VERSION_UNIQUE, "OFFRE_MODIFIEE_EN_PARALLELE",
                "L'offre vient d'être modifiée : rechargez-la avant de l'enregistrer.");
    }
}
