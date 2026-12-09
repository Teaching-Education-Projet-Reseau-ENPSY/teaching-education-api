package com.yowyob.teachingeducation.plateforme.application.port.out;

import com.yowyob.teachingeducation.plateforme.domain.NotificationMetier;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import java.time.Instant;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface NotificationRepositoryPort {

    Mono<NotificationMetier> enregistrer(NotificationMetier notification);

    Mono<NotificationMetier> trouver(UUID id, String destinataireId);

    Flux<NotificationMetier> page(String destinataireId, PageDemandee page);

    Mono<Long> compter(String destinataireId);

    Mono<Long> compterInstitution(UUID institutionId);

    Mono<Long> compterTous();

    Flux<NotificationMetier> aRelancer(Instant maintenant);

    Flux<NotificationMetier> echecs(PageDemandee page);

    Mono<Long> compterEchecs();
}
