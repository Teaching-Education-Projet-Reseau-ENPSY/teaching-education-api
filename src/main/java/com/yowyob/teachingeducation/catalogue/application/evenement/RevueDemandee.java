package com.yowyob.teachingeducation.catalogue.application.evenement;

import java.time.Instant;
import java.util.UUID;

/**
 * Charge de {@code catalogue.revue.demandee} : une version vient d'être soumise à la revue (CU36).
 * Clé : {@code revue-demandee:<decisionId>} (une version refusée puis
 * resoumise est une nouvelle demande). Abonné : le catalogue lui-même (notifications) ; tous les cours.
 */
public record RevueDemandee(UUID coursId, int version, String auteurId, UUID institutionId, String diffusion,
        String titre, Instant soumiseLe) {
}
