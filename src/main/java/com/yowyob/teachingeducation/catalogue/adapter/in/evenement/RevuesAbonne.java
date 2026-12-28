package com.yowyob.teachingeducation.catalogue.adapter.in.evenement;

import com.yowyob.teachingeducation.catalogue.application.evenement.RevueDecidee;
import com.yowyob.teachingeducation.catalogue.application.evenement.RevueDemandee;
import com.yowyob.teachingeducation.catalogue.application.port.in.SuivreRevuesUseCase;
import com.yowyob.teachingeducation.shared.evenement.AbonneEvenement;
import com.yowyob.teachingeducation.shared.evenement.EvenementRecu;
import java.util.Set;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/** Notifications de la revue, après la validation de la soumission ou de la décision (docs/evenements.md). */
@Component
class RevuesAbonne implements AbonneEvenement {

    static final String DEMANDEE = "catalogue.revue.demandee";
    static final String DECIDEE = "catalogue.revue.decidee";

    private final SuivreRevuesUseCase revues;

    RevuesAbonne(SuivreRevuesUseCase revues) {
        this.revues = revues;
    }

    @Override
    public String nom() {
        return "catalogue.notifications-revue";
    }

    @Override
    public Set<String> types() {
        return Set.of(DEMANDEE, DECIDEE);
    }

    @Override
    public Mono<Void> traiter(EvenementRecu evenement) {
        return DEMANDEE.equals(evenement.type())
                ? revues.revueDemandee(evenement.charge(RevueDemandee.class))
                : revues.revueDecidee(evenement.charge(RevueDecidee.class));
    }
}
