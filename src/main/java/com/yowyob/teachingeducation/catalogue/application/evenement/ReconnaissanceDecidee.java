package com.yowyob.teachingeducation.catalogue.application.evenement;

import java.time.Instant;
import java.util.UUID;

/**
 * Charge de {@code catalogue.reconnaissance.decidee} (TE-15-03). Clé :
 * {@code reconnaissance-decidee:<demandeId>}. Abonné : le catalogue (notification à l'auteur).
 */
public record ReconnaissanceDecidee(UUID demandeId, UUID coursId, String auteurId, String decision, String motif,
        Instant decideeLe) {
}
