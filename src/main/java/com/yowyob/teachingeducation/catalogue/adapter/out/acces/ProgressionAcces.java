package com.yowyob.teachingeducation.catalogue.adapter.out.acces;

import com.yowyob.teachingeducation.acces.application.port.in.LireSuiviInterneUseCase;
import com.yowyob.teachingeducation.acces.application.port.in.LireSuiviInterneUseCase.SuiviUnite;
import com.yowyob.teachingeducation.catalogue.application.port.out.ProgressionPort;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Progression lue chez M8 par sa lecture interne (sans contrôle de l'appelant : l'administrateur qui
 * délivre n'a pas le droit de lire l'unité). Une unité est terminée quand M8 la donne à 100 %
 * (éléments consommés ou téléchargement accepté) ; une unité que M8 ne connaît pas n'est pas suivie.
 */
@Component
class ProgressionAcces implements ProgressionPort {

    private final LireSuiviInterneUseCase suivi;

    ProgressionAcces(LireSuiviInterneUseCase suivi) {
        this.suivi = suivi;
    }

    @Override
    public Mono<Boolean> aTermine(String apprenantId, UUID coursId, Set<UUID> obligatoires, Set<UUID> unites) {
        if (!obligatoires.isEmpty()) {
            return suivis(apprenantId, obligatoires).collectList()
                    .map(liste -> liste.size() == obligatoires.size() && liste.stream().allMatch(SuiviUnite::terminee));
        }
        // Flux.empty().any(...) vaut faux : une version sans unité ne donne rien.
        return suivis(apprenantId, unites).any(s -> s.droitActif() || s.commencee());
    }

    private Flux<SuiviUnite> suivis(String apprenantId, Set<UUID> unites) {
        return Flux.fromIterable(unites).concatMap(u -> suivi.suivi(apprenantId, u.toString()));
    }
}
