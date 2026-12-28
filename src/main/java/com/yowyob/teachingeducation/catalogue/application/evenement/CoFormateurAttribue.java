package com.yowyob.teachingeducation.catalogue.application.evenement;

import java.time.Instant;
import java.util.UUID;

/**
 * Charge de {@code catalogue.co_formateur.attribue}. Clé : {@code co-formateur-attribue:<attributionId>}.
 * M8 crée le droit {@code CO_FORMATEUR} sur le cours (référence d'origine {@code attribution:<id>}).
 *
 * @param institutionId nul pour un cours public
 */
public record CoFormateurAttribue(UUID attributionId, UUID coursId, UUID institutionId, String coFormateurId,
        Instant attribueLe) {
}
