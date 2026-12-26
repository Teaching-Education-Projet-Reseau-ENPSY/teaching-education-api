package com.yowyob.teachingeducation.acces.adapter.in.evenement;

import com.yowyob.teachingeducation.acces.application.port.in.GererAvoirUseCase;
import com.yowyob.teachingeducation.shared.evenement.AbonneEvenement;
import com.yowyob.teachingeducation.shared.evenement.EvenementRecu;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/** Paiement tardif ou en double converti en avoir par M7 : l'apprenant reçoit un avoir, sans commission. */
@Component
class CrediterAvoirApresConversion implements AbonneEvenement {

    private final GererAvoirUseCase avoirs;

    CrediterAvoirApresConversion(GererAvoirUseCase avoirs) {
        this.avoirs = avoirs;
    }

    @Override
    public String nom() {
        return "acces.credit-avoir-apres-conversion";
    }

    @Override
    public Set<String> types() {
        return Set.of("vente.paiement.converti_en_avoir");
    }

    @Override
    public Mono<Void> traiter(EvenementRecu evenement) {
        Conversion c = evenement.charge(Conversion.class);
        return avoirs.crediter(c.acheteurId(), c.paiementId().toString(), c.montantXaf());
    }

    record Conversion(UUID paiementId, String acheteurId, long montantXaf) {
    }
}
