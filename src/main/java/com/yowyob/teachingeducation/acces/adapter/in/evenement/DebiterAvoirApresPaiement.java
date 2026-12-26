package com.yowyob.teachingeducation.acces.adapter.in.evenement;

import com.yowyob.teachingeducation.acces.application.port.in.GererAvoirUseCase;
import com.yowyob.teachingeducation.shared.evenement.AbonneEvenement;
import com.yowyob.teachingeducation.shared.evenement.EvenementRecu;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/** Paiement confirmé dont une partie a été réglée par un avoir : l'avoir diminue d'autant. */
@Component
class DebiterAvoirApresPaiement implements AbonneEvenement {

    private final GererAvoirUseCase avoirs;

    DebiterAvoirApresPaiement(GererAvoirUseCase avoirs) {
        this.avoirs = avoirs;
    }

    @Override
    public String nom() {
        return "acces.debit-avoir-apres-paiement";
    }

    @Override
    public Set<String> types() {
        return Set.of("vente.paiement.confirme");
    }

    @Override
    public Mono<Void> traiter(EvenementRecu evenement) {
        Paiement p = evenement.charge(Paiement.class);
        return p.avoirUtiliseXaf() > 0
                ? avoirs.debiter(p.acheteurId(), p.paiementId().toString(), p.avoirUtiliseXaf())
                : Mono.empty();
    }

    record Paiement(UUID paiementId, String acheteurId, long avoirUtiliseXaf) {
    }
}
