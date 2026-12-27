package com.yowyob.teachingeducation.comptes.application.service;

import com.yowyob.teachingeducation.comptes.application.port.in.TraiterExportsUseCase;
import com.yowyob.teachingeducation.comptes.application.port.in.TraiterSuppressionsUseCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * Tâches du module comptes :
 * <ul>
 *   <li>reprise des suppressions différées (CU02, 3a1) : exécutées dès que M8 ne signale plus de
 *   versement en cours. À compléter par un abonné à l'événement de clôture d'un versement quand M8
 *   le publiera ;</li>
 *   <li>nettoyage des exports (CU02, étapes 3-4) : archives échues supprimées, préparations
 *   interrompues mises en échec.</li>
 * </ul>
 */
@Component
@EnableScheduling
@ConditionalOnProperty(prefix = "teaching.comptes", name = "taches-actives", havingValue = "true", matchIfMissing = true)
class TachesComptes {

    private static final Logger JOURNAL = LoggerFactory.getLogger(TachesComptes.class);

    private final TraiterSuppressionsUseCase suppressions;
    private final TraiterExportsUseCase exports;

    TachesComptes(TraiterSuppressionsUseCase suppressions, TraiterExportsUseCase exports) {
        this.suppressions = suppressions;
        this.exports = exports;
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

    @Scheduled(fixedDelayString = "${teaching.comptes.exports.nettoyage:PT1H}", initialDelayString = "PT5M")
    void nettoyerExports() {
        exports.nettoyer()
                .doOnNext(n -> {
                    if (n > 0) {
                        JOURNAL.info("{} export(s) de données expiré(s) ou mis en échec.", n);
                    }
                })
                .onErrorResume(e -> {
                    JOURNAL.warn("Nettoyage des exports interrompu : {}", e.toString());
                    return Mono.empty();
                })
                .block();
    }
}
