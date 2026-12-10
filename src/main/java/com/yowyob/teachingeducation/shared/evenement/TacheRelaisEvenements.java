package com.yowyob.teachingeducation.shared.evenement;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Lance le relais à intervalle régulier ({@code teaching.evenements.intervalle}, 2 s par défaut). */
@Component
@EnableScheduling
@ConditionalOnProperty(prefix = "teaching.evenements", name = "relais-actif", havingValue = "true",
        matchIfMissing = true)
class TacheRelaisEvenements {

    private static final Logger JOURNAL = LoggerFactory.getLogger(TacheRelaisEvenements.class);

    private final RelaisEvenements relais;

    TacheRelaisEvenements(RelaisEvenements relais) {
        this.relais = relais;
    }

    @Scheduled(fixedDelayString = "${teaching.evenements.intervalle:PT2S}", initialDelayString = "PT10S")
    void relayer() {
        try {
            relais.relayer().block();
        } catch (RuntimeException e) {
            JOURNAL.warn("Relais des événements interrompu : {}", e.toString());
        }
    }
}
