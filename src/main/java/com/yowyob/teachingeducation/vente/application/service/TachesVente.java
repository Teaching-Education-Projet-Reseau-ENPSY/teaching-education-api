package com.yowyob.teachingeducation.vente.application.service;

import com.yowyob.teachingeducation.vente.application.port.in.TraiterPaiementsUseCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * Tâches planifiées du module vente : rattrapage des paiements par séquestre restés en suspens
 * (toutes les 2 minutes ; docs/kernel/sequestre.md, « Double paiement ») et expiration des commandes
 * non payées sous 24 heures (RNF-03). Chaque passage traite un lot limité (convention M1).
 */
@Component
@EnableScheduling
@ConditionalOnProperty(prefix = "teaching.vente", name = "taches-actives", havingValue = "true", matchIfMissing = true)
class TachesVente {

    private static final Logger JOURNAL = LoggerFactory.getLogger(TachesVente.class);

    private final TraiterPaiementsUseCase traitements;

    TachesVente(TraiterPaiementsUseCase traitements) {
        this.traitements = traitements;
    }

    @Scheduled(fixedDelayString = "${teaching.vente.rattrapage:PT5M}", initialDelayString = "PT1M")
    void rattraper() {
        traitements.rattraper()
                .doOnNext(n -> {
                    if (n > 0) {
                        JOURNAL.info("{} paiement(s) repris par le rattrapage.", n);
                    }
                })
                .onErrorResume(e -> {
                    JOURNAL.warn("Rattrapage des paiements interrompu : {}", e.toString());
                    return Mono.empty();
                })
                .block();
    }

    @Scheduled(fixedDelayString = "PT5M", initialDelayString = "PT2M")
    void expirer() {
        traitements.expirerCommandes()
                .doOnNext(n -> {
                    if (n > 0) {
                        JOURNAL.info("{} commande(s) expirée(s).", n);
                    }
                })
                .onErrorResume(e -> {
                    JOURNAL.warn("Expiration des commandes interrompue : {}", e.toString());
                    return Mono.empty();
                })
                .block();
    }
}
