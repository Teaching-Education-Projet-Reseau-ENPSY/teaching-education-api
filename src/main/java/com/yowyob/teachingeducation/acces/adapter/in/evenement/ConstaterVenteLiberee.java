package com.yowyob.teachingeducation.acces.adapter.in.evenement;

import com.yowyob.teachingeducation.acces.application.port.in.RegistreRevenusUseCase;
import com.yowyob.teachingeducation.shared.evenement.AbonneEvenement;
import com.yowyob.teachingeducation.shared.evenement.EvenementRecu;
import java.util.Set;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/** Séquestre libéré par le Kernel : le registre constate le prix, la part du vendeur et la commission. */
@Component
class ConstaterVenteLiberee implements AbonneEvenement {

    private final RegistreRevenusUseCase registre;

    ConstaterVenteLiberee(RegistreRevenusUseCase registre) {
        this.registre = registre;
    }

    @Override
    public String nom() {
        return "acces.registre-vente-liberee";
    }

    @Override
    public Set<String> types() {
        return Set.of("vente.sequestre.libere");
    }

    @Override
    public Mono<Void> traiter(EvenementRecu evenement) {
        Liberation l = evenement.charge(Liberation.class);
        return registre.constaterLiberation(l.sequestreId(), l.vendeurId(), l.montantXaf(), l.partVendeurXaf(),
                l.partPlateformeXaf());
    }

    record Liberation(String sequestreId, String vendeurId, long montantXaf, long partVendeurXaf,
            long partPlateformeXaf) {
    }
}
