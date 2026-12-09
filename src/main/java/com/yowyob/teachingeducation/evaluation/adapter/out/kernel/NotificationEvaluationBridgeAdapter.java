package com.yowyob.teachingeducation.evaluation.adapter.out.kernel;

import com.yowyob.teachingeducation.evaluation.application.port.out.NotificationEvaluationPort;
import java.util.Collection;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * Pont vers la façade NOTIFICATION du module plateforme (M9). Conformément à docs/CONVENTIONS.md,
 * le module évaluation n'appelle pas NotificationKernelClient directement.
 */
@Component
class NotificationEvaluationBridgeAdapter implements NotificationEvaluationPort {

    private static final Logger LOGGER = LoggerFactory.getLogger(NotificationEvaluationBridgeAdapter.class);

    @Override
    public Mono<Void> notifierDevoirPublie(UUID institutionId, UUID devoirId, String titre) {
        LOGGER.info("Événement notification [DEVOIR_PUBLIE] institution={}, devoir={}, titre={}",
                institutionId, devoirId, titre);
        return Mono.empty();
    }

    @Override
    public Mono<Void> notifierNotesPubliees(UUID institutionId, UUID evaluationId, String titre,
            Collection<String> etudiantsIds) {
        LOGGER.info("Événement notification [NOTES_PUBLIEES] institution={}, evaluation={}, destinataires={}",
                institutionId, evaluationId, etudiantsIds.size());
        return Mono.empty();
    }

    @Override
    public Mono<Void> notifierNoteCorrigee(UUID institutionId, UUID evaluationId, String etudiantId, String motif) {
        LOGGER.info("Événement notification [NOTE_CORRIGEE] institution={}, evaluation={}, etudiant={}",
                institutionId, evaluationId, etudiantId);
        return Mono.empty();
    }
}
