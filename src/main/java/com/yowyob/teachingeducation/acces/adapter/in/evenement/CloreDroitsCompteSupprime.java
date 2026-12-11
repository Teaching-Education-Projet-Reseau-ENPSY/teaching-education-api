package com.yowyob.teachingeducation.acces.adapter.in.evenement;

import com.yowyob.teachingeducation.acces.application.port.in.RevoquerDroitUseCase;
import com.yowyob.teachingeducation.shared.evenement.AbonneEvenement;
import com.yowyob.teachingeducation.shared.evenement.EvenementRecu;
import java.util.Set;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

@Component
class CloreDroitsCompteSupprime implements AbonneEvenement {

    private final RevoquerDroitUseCase droits;

    CloreDroitsCompteSupprime(RevoquerDroitUseCase droits) {
        this.droits = droits;
    }

    @Override
    public String nom() {
        return "acces.droits-compte-supprime";
    }

    @Override
    public Set<String> types() {
        return Set.of("comptes.compte.supprime");
    }

    @Override
    public Mono<Void> traiter(EvenementRecu evenement) {
        CompteSupprime compte = evenement.charge(CompteSupprime.class);
        return droits.revoquerTousLesDroits(compte.utilisateurId(), "compte supprimé").then();
    }

    record CompteSupprime(String utilisateurId) {
    }
}
