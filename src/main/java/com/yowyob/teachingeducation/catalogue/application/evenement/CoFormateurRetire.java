package com.yowyob.teachingeducation.catalogue.application.evenement;

import java.time.Instant;
import java.util.UUID;

/**
 * Charge de {@code catalogue.co_formateur.retire}. Clé : {@code co-formateur-retire:<attributionId>}.
 * M8 révoque le droit {@code CO_FORMATEUR} créé par l'attribution.
 */
public record CoFormateurRetire(UUID attributionId, UUID coursId, UUID institutionId, String coFormateurId,
        String motif, Instant retireLe) {
}
