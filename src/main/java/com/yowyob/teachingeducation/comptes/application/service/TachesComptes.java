package com.yowyob.teachingeducation.comptes.application.service;

import com.yowyob.teachingeducation.comptes.application.port.in.TraiterSuppressionsUseCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * Reprise des suppressions différées (CU02, 3a1) : exécutées dès que M8 ne signale plus de
 * versement en cours. À compléter par un abonné à l'événement de clôture d'un versement quand M8
 * le publiera.
 */
@Component
@EnableScheduling
@ConditionalOnProperty(prefix = "teaching.comptes", name = "taches-actives", havingValue = "true", matchIfMissing = true)
class TachesComptes {

    private static final Logger JOURNAL = LoggerFactory.getLogger(TachesComptes.class);

    private final TraiterSuppressionsUseCase suppressions;

    TachesComptes(TraiterSuppressionsUseCase suppressions) {
        this.suppressions = suppressions;
    }

    @Scheduled(fixedDelayString = "${teaching.comptes.reprise-suppressions:PT1H}", initialDelayString = "PT3M")
    void reprendreSuppressions() {
        suppressions.reprendreDifferees()
                .doOnNext(n -> {
                    if (n > 0) {
                        JOURNAL.info("{} suppression(s) de compte différée(s) exécutée(s).", n);
                    }
                })
                .onErrorResume(e -> {
                    JOURNAL.warn("Reprise des suppressions interrompue : {}", e.toString());
                    return Mono.empty();
                })
                .block();
    }
}
