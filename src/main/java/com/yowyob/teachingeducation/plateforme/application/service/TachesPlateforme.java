package com.yowyob.teachingeducation.plateforme.application.service;

import com.yowyob.teachingeducation.plateforme.application.port.in.GererAccesSupportUseCase;
import com.yowyob.teachingeducation.plateforme.application.port.in.NotifierUseCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@EnableScheduling
class TachesPlateforme {

    private static final Logger JOURNAL = LoggerFactory.getLogger(TachesPlateforme.class);

    private final NotifierUseCase notifications;
    private final GererAccesSupportUseCase support;

    TachesPlateforme(NotifierUseCase notifications, GererAccesSupportUseCase support) {
        this.notifications = notifications;
        this.support = support;
    }

    @Scheduled(fixedDelayString = "PT30S", initialDelayString = "PT45S")
    void relancerNotifications() {
        notifications.relancerEnAttente()
                .doOnNext(n -> {
                    if (n > 0) {
                        JOURNAL.info("{} notification(s) relancée(s).", n);
                    }
                })
                .onErrorResume(e -> {
                    JOURNAL.warn("Relance des notifications : {}", e.toString());
                    return reactor.core.publisher.Mono.empty();
                })
                .block();
    }

    @Scheduled(fixedDelayString = "PT5M", initialDelayString = "PT2M")
    void fermerAccesSupportExpires() {
        support.expirerEchus()
                .onErrorResume(e -> {
                    JOURNAL.warn("Expiration des accès support : {}", e.toString());
                    return reactor.core.publisher.Mono.empty();
                })
                .block();
    }
}
