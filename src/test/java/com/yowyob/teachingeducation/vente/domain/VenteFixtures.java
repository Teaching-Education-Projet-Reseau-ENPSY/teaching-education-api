package com.yowyob.teachingeducation.vente.domain;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Objets du domaine prêts à l'emploi pour les tests des autres paquets. */
public final class VenteFixtures {

    private static final Instant T0 = Instant.parse("2027-01-10T09:00:00Z");

    private VenteFixtures() {
    }

    /** Paiement préparé de 1 000 XAF (900 vendeur, 100 plateforme). */
    public static Paiement paiementPrepare() {
        LigneDevis l = new LigneDevis(UUID.randomUUID(), "v1", 1, Set.of(UUID.randomUUID()), false, 1_000, 1_000, 0,
                false, "e");
        Commande c = Commande.depuis(DevisAchat.nouveau("awa", List.of(l), T0, Duration.ofMinutes(15)), T0,
                Duration.ofHours(24));
        return Paiement.preparer(null, c, "org-v1", PartsSequestre.calculer(1_000, new BigDecimal("0.1")),
                new Paiement.Portefeuilles("w-acheteur", "w-vendeur", "w-plateforme"), T0);
    }
}
