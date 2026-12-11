package com.yowyob.teachingeducation.vente;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Paramètres du module vente ({@code teaching.vente.*}). Valeurs par défaut : décisions D3 et RNF-03
 * du cahier des charges (à valider).
 *
 * @param prixGaranti        durée de garantie du prix d'un devis (D3 : 15 minutes)
 * @param expirationCommande délai de paiement d'une commande avant expiration (RNF-03 : 24 heures)
 * @param rapprochement      intervalle d'interrogation du prestataire pour les paiements en cours (15 minutes)
 * @param delaiAvantInconnu  sans nouvelle du prestataire après ce délai, un paiement initié devient inconnu
 * @param modePaiement       {@code SIMULE} (développement, démonstration) ou {@code KERNEL} (core PAYMENT)
 * @param tachesActives      active les tâches planifiées (rapprochement, expiration)
 */
@ConfigurationProperties(prefix = "teaching.vente")
public record VenteProperties(
        @DefaultValue("PT15M") Duration prixGaranti,
        @DefaultValue("PT24H") Duration expirationCommande,
        @DefaultValue("PT15M") Duration rapprochement,
        @DefaultValue("PT2M") Duration delaiAvantInconnu,
        @DefaultValue("SIMULE") ModePaiement modePaiement,
        @DefaultValue("true") boolean tachesActives) {

    public enum ModePaiement { SIMULE, KERNEL }
}
