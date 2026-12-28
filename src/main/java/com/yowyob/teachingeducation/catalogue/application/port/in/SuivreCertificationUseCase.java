package com.yowyob.teachingeducation.catalogue.application.port.in;

import com.yowyob.teachingeducation.catalogue.domain.EtatEmetteur;
import com.yowyob.teachingeducation.catalogue.domain.ResultatPublie;
import java.time.Instant;
import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * Ce que la certification apprend des autres modules et ce qu'elle annonce, par les abonnés aux
 * événements (docs/evenements.md). Appelé après la validation de la transaction émettrice : chaque
 * méthode est idempotente.
 */
public interface SuivreCertificationUseCase {

    /**
     * État d'une institution (événements {@code institutions.institution.*} de M3). Un état plus ancien
     * que celui connu est ignoré ; une révocation est définitive.
     */
    Mono<Void> etatInstitution(UUID institutionId, EtatEmetteur etat, Instant depuis);

    /** Résultat publié par M5 ; un événement déjà reçu (même clé) est ignoré. */
    Mono<Void> resultatPublie(String cleEvenement, ResultatPublie resultat);

    /** Prévient le titulaire d'un document délivré. */
    Mono<Void> documentEmis(UUID documentId);

    /** Prévient l'auteur de la décision sur sa demande de reconnaissance. */
    Mono<Void> reconnaissanceDecidee(UUID demandeId);
}
