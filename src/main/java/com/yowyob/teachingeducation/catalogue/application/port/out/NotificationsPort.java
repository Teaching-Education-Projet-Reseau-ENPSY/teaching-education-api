package com.yowyob.teachingeducation.catalogue.application.port.out;

import java.util.UUID;
import reactor.core.publisher.Mono;

/** Notifications aux utilisateurs, par la façade NOTIFICATION du module plateforme (M9). */
public interface NotificationsPort {

    enum Sujet {
        /** Une version attend la validation. */
        COURS_SOUMIS,
        /** Une version a été publiée, refusée ou retirée. */
        COURS_DECIDE,
        /** Une attestation ou un certificat a été délivré. */
        DOCUMENT_DELIVRE,
        /** Une demande de reconnaissance a été acceptée ou refusée. */
        RECONNAISSANCE_DECIDEE
    }

    /** @param institutionId institution du cours de campus, {@code null} pour un cours public */
    Mono<Void> notifier(String destinataireId, UUID institutionId, Sujet sujet, String titre, String corps);
}
