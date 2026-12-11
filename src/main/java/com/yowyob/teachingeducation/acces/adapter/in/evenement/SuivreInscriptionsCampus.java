package com.yowyob.teachingeducation.acces.adapter.in.evenement;

import com.yowyob.teachingeducation.acces.application.port.in.SuivreInscriptionUseCase;
import com.yowyob.teachingeducation.shared.evenement.AbonneEvenement;
import com.yowyob.teachingeducation.shared.evenement.EvenementRecu;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

@Component
class SuivreInscriptionsCampus implements AbonneEvenement {

    private static final String CREEE = "campus.inscription.creee";
    private static final String RETIREE = "campus.inscription.retiree";
    private static final String SUSPENDUE = "campus.inscription.suspendue";
    private static final String REACTIVEE = "campus.inscription.reactivee";

    private final SuivreInscriptionUseCase inscriptions;

    SuivreInscriptionsCampus(SuivreInscriptionUseCase inscriptions) {
        this.inscriptions = inscriptions;
    }

    @Override
    public String nom() {
        return "acces.suivi-inscriptions";
    }

    @Override
    public Set<String> types() {
        return Set.of(CREEE, RETIREE, SUSPENDUE, REACTIVEE);
    }

    @Override
    public Mono<Void> traiter(EvenementRecu evenement) {
        Inscription i = evenement.charge(Inscription.class);
        return switch (evenement.type()) {
            case CREEE -> inscriptions.creee(i.inscriptionId(), i.institutionId(), i.etudiantId(),
                    i.programmeVersionId());
            case RETIREE -> inscriptions.retiree(i.inscriptionId(), i.institutionId());
            case SUSPENDUE -> inscriptions.suspendue(i.inscriptionId(), i.institutionId(), i.depuis());
            case REACTIVEE -> inscriptions.reactivee(i.inscriptionId(), i.institutionId(), i.depuis());
            default -> Mono.error(new IllegalStateException("Type inattendu : " + evenement.type()));
        };
    }

    record Inscription(UUID inscriptionId, UUID institutionId, String etudiantId, UUID programmeVersionId,
            Instant depuis) {
    }
}
