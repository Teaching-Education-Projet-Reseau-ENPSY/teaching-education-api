package com.yowyob.teachingeducation.catalogue.adapter.out.acces;

import com.yowyob.teachingeducation.acces.application.port.in.SuivreProgressionUseCase;
import com.yowyob.teachingeducation.catalogue.application.port.out.ProgressionPort;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import java.math.BigDecimal;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Progression lue chez M8 par son port d'entrée : une unité est terminée quand sa progression atteint
 * 100 % (éléments consommés ou téléchargement accepté). Une unité que M8 ne connaît pas, ou dont il
 * refuse la lecture à l'appelant, compte comme non terminée.
 */
@Component
class ProgressionAcces implements ProgressionPort {

    private final SuivreProgressionUseCase progression;

    ProgressionAcces(SuivreProgressionUseCase progression) {
        this.progression = progression;
    }

    @Override
    public Mono<Boolean> aTermine(String apprenantId, UUID coursId, Set<UUID> unites) {
        return Flux.fromIterable(unites)
                .concatMap(unite -> progression.progressionUnite(apprenantId, unite.toString())
                        .map(vue -> vue.progression() != null && vue.progression().compareTo(BigDecimal.ONE) >= 0)
                        .onErrorResume(Erreurs.RessourceIntrouvable.class, e -> Mono.just(false))
                        .onErrorResume(Erreurs.AccesRefuse.class, e -> Mono.just(false))
                        .defaultIfEmpty(false))
                .all(Boolean::booleanValue);
    }
}
