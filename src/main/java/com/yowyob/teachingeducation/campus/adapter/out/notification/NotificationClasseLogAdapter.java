package com.yowyob.teachingeducation.campus.adapter.out.notification;

import com.yowyob.teachingeducation.campus.application.port.out.NotificationClassePort;
import com.yowyob.teachingeducation.campus.domain.RessourceClasse;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * Adaptateur de notification pour CU17 (« Notifier les membres »).
 * Point de branchement vers la façade NOTIFICATION du module plateforme (M9) dès qu'elle est disponible.
 */
@Component
class NotificationClasseLogAdapter implements NotificationClassePort {

    private static final Logger log = LoggerFactory.getLogger(NotificationClasseLogAdapter.class);

    @Override
    public Mono<Void> notifierPublicationRessource(
            UUID institutionId, UUID classeId, RessourceClasse ressource, List<String> destinatairesIds) {
        return Mono.fromRunnable(() -> log.info(
                "CU17 - Notification publication ressource [institution={}, classe={}, ressource={}, titre='{}', destinataires={}]",
                institutionId,
                classeId,
                ressource.id(),
                ressource.titre(),
                destinatairesIds.size()));
    }
}