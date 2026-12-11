package com.yowyob.teachingeducation.evaluation.adapter.out.kernel;

import com.yowyob.teachingeducation.evaluation.application.port.out.InscriptionsCampusPort;
import com.yowyob.teachingeducation.evaluation.application.port.out.NotificationEvaluationPort;
import com.yowyob.teachingeducation.plateforme.application.port.in.NotifierUseCase;
import com.yowyob.teachingeducation.plateforme.application.port.in.NotifierUseCase.EnvoyerNotificationCommande;
import com.yowyob.teachingeducation.plateforme.domain.ModeleNotification;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Pont vers la façade NOTIFICATION du module plateforme (M9). Conformément à docs/CONVENTIONS.md, le
 * module évaluation n'appelle pas NotificationKernelClient directement. Un échec d'envoi est journalisé
 * et n'annule jamais l'opération métier.
 */
@Component
class NotificationEvaluationBridgeAdapter implements NotificationEvaluationPort {

    private static final Logger LOGGER = LoggerFactory.getLogger(NotificationEvaluationBridgeAdapter.class);

    private final NotifierUseCase notifications;
    private final InscriptionsCampusPort inscriptions;

    NotificationEvaluationBridgeAdapter(NotifierUseCase notifications, InscriptionsCampusPort inscriptions) {
        this.notifications = notifications;
        this.inscriptions = inscriptions;
    }

    @Override
    public Mono<Void> notifierDevoirPublie(UUID institutionId, UUID devoirId, UUID matiereId, String titre) {
        return inscriptions.etudiantsInscrits(institutionId, matiereId)
                .concatMap(etudiantId -> envoyer(institutionId, etudiantId, ModeleNotification.RESSOURCE_DISPONIBLE,
                        "Nouveau devoir : " + titre, "Un devoir vient d'être publié : " + titre + ".",
                        Map.of("devoirId", devoirId.toString())))
                .then();
    }

    @Override
    public Mono<Void> notifierNotesPubliees(UUID institutionId, UUID evaluationId, String titre,
            Collection<String> etudiantsIds) {
        return Flux.fromIterable(etudiantsIds)
                .concatMap(etudiantId -> envoyer(institutionId, etudiantId, ModeleNotification.NOTE_PUBLIEE,
                        "Note publiée : " + titre, "Votre note pour « " + titre + " » est disponible.",
                        Map.of("evaluationId", evaluationId.toString())))
                .then();
    }

    @Override
    public Mono<Void> notifierNoteCorrigee(UUID institutionId, UUID evaluationId, String etudiantId, String motif) {
        return envoyer(institutionId, etudiantId, ModeleNotification.NOTE_PUBLIEE,
                "Note corrigée", "Votre note a été corrigée. Motif : " + motif,
                Map.of("evaluationId", evaluationId.toString()));
    }

    private Mono<Void> envoyer(UUID institutionId, String destinataireId, ModeleNotification modele, String titre,
            String corps, Map<String, String> variables) {
        return notifications.envoyer(new EnvoyerNotificationCommande(
                        destinataireId, institutionId, modele, titre, corps, variables))
                .then()
                .onErrorResume(e -> {
                    LOGGER.warn("Notification {} non envoyée à {} : {}", modele, destinataireId, e.toString());
                    return Mono.empty();
                });
    }
}
