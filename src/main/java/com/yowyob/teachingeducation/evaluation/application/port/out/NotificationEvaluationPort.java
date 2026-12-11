package com.yowyob.teachingeducation.evaluation.application.port.out;

import java.util.Collection;
import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * Port de notification des événements d'évaluation, relié à la façade NOTIFICATION du module
 * plateforme (M9). Un échec d'envoi ne doit jamais annuler l'opération métier.
 */
public interface NotificationEvaluationPort {

    Mono<Void> notifierDevoirPublie(UUID institutionId, UUID devoirId, UUID matiereId, String titre);

    Mono<Void> notifierNotesPubliees(UUID institutionId, UUID evaluationId, String titre, Collection<String> etudiantsIds);

    Mono<Void> notifierNoteCorrigee(UUID institutionId, UUID evaluationId, String etudiantId, String motif);
}
