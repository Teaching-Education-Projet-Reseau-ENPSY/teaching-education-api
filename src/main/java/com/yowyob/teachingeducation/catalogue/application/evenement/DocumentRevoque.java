package com.yowyob.teachingeducation.catalogue.application.evenement;

import java.time.Instant;
import java.util.UUID;

/** Charge de {@code certification.document.revoque} (TE-14-11). Clé : {@code document-revoque:<documentId>}. */
public record DocumentRevoque(UUID documentId, String type, UUID coursId, int version, UUID institutionId,
        String titulaireId, String motif, Instant revoqueLe) {
}
