package com.yowyob.teachingeducation.catalogue.application.evenement;

import java.time.Instant;
import java.util.UUID;

/**
 * Charge de {@code catalogue.revue.decidee} : une version vient d'être publiée, refusée ou retirée
 * (CU39). Clé : {@code revue-decidee:<decisionId>}. Abonné : le
 * catalogue lui-même (notification de l'auteur) ; tous les cours, campus compris.
 *
 * @param decision PUBLIEE, REFUSEE ou RETIREE
 */
public record RevueDecidee(UUID coursId, int version, String decision, String motif, String auteurId,
        UUID institutionId, String titre, Instant decideLe) {
}
