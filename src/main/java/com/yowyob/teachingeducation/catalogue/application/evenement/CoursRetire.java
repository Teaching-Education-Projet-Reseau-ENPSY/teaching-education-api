package com.yowyob.teachingeducation.catalogue.application.evenement;

import java.util.UUID;

/**
 * Charge de {@code catalogue.cours.retire} (clé : {@code cours-retire:<coursId>:v<version>}).
 * Abonné : M7 (retrait de l'offre). Les détenteurs gardent la version qu'ils ont payée.
 */
public record CoursRetire(UUID coursId, int version, String motif, String diffusion, UUID institutionId) {
}
