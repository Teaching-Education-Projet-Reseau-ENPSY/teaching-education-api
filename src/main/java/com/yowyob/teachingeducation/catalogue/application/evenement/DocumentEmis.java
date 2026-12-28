package com.yowyob.teachingeducation.catalogue.application.evenement;

import java.time.Instant;
import java.util.UUID;

/**
 * Charge de {@code certification.document.emis} (TE-14-11). Clé : {@code document-emis:<documentId>}.
 * Ni code public ni nom du titulaire : le code ne circule que vers son titulaire.
 */
public record DocumentEmis(UUID documentId, String type, UUID coursId, int version, UUID institutionId,
        String titulaireId, Instant emisLe) {
}
