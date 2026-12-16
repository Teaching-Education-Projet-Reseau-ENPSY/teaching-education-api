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
 * Implémentation temporaire par journalisation pour CU17 (« Notifier les membres »).
 *
 * <p>À remplacer par l'adaptateur appelant la façade de notifications du module {@code plateforme} (M9)
 * dès que le contrat de notification multi-canal sera exposé.
 */
@Component
class NotificationClasseLogAdapter implements NotificationClassePort {

    private static final Logger log = LoggerFactory.getLogger(NotificationClasseLogAdapter.class);

    @Override
    public Mono<Void> notifierPublicationRessource(
            UUID institutionId, UUID classeId, RessourceClasse ressource, List<String> destinatairesIds) {
        return Mono.fromRunnable(() -> log.info(
                "CU17 [En attente façade M9] - Notification publication ressource [institution={}, classe={}, ressource={}, titre='{}', destinataires={}]",
                institutionId,
                classeId,
                ressource.id(),
                ressource.titre(),
                destinatairesIds.size()));
    }
}