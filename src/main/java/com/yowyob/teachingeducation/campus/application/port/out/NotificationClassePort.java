package com.yowyob.teachingeducation.campus.application.port.out;

import com.yowyob.teachingeducation.campus.domain.RessourceClasse;
import java.util.List;
import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * Point d'appel vers la façade NOTIFICATION (M9) lors de la publication d'une ressource de classe (CU17).
 */
public interface NotificationClassePort {

    Mono<Void> notifierPublicationRessource(
            UUID institutionId, UUID classeId, RessourceClasse ressource, List<String> destinatairesIds);
}