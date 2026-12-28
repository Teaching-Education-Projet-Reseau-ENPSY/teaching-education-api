package com.yowyob.teachingeducation.acces.adapter.in.evenement;

import com.yowyob.teachingeducation.acces.application.port.in.AccorderDroitUseCase;
import com.yowyob.teachingeducation.acces.application.port.in.AccorderDroitUseCase.AccorderDroitCommande;
import com.yowyob.teachingeducation.acces.application.port.in.RevoquerDroitUseCase;
import com.yowyob.teachingeducation.acces.domain.OrigineDroit;
import com.yowyob.teachingeducation.acces.domain.TypeCible;
import com.yowyob.teachingeducation.shared.evenement.AbonneEvenement;
import com.yowyob.teachingeducation.shared.evenement.EvenementRecu;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * Co-formateur (M6, CU38) : l'attribution crée un droit {@code CO_FORMATEUR} sur le cours entier, son
 * retrait le révoque. Référence d'origine {@code attribution:<id>} : rejouer un événement ne crée ni
 * ne révoque rien de plus.
 */
@Component
class DroitsCoFormateur implements AbonneEvenement {

    static final String ATTRIBUE = "catalogue.co_formateur.attribue";
    static final String RETIRE = "catalogue.co_formateur.retire";

    private final AccorderDroitUseCase accorder;
    private final RevoquerDroitUseCase revoquer;

    DroitsCoFormateur(AccorderDroitUseCase accorder, RevoquerDroitUseCase revoquer) {
        this.accorder = accorder;
        this.revoquer = revoquer;
    }

    @Override
    public String nom() {
        return "acces.co-formateurs";
    }

    @Override
    public Set<String> types() {
        return Set.of(ATTRIBUE, RETIRE);
    }

    @Override
    public Mono<Void> traiter(EvenementRecu evenement) {
        Attribution a = evenement.charge(Attribution.class);
        String reference = "attribution:" + a.attributionId();
        if (RETIRE.equals(evenement.type())) {
            String motif = "co-formateur retiré" + (a.motif() == null ? "" : " (" + a.motif() + ")");
            return revoquer.revoquerParReference(OrigineDroit.CO_FORMATEUR, reference, motif).then();
        }
        return accorder.accorder(new AccorderDroitCommande(a.coFormateurId(), TypeCible.COURS, a.coursId().toString(),
                a.institutionId(), OrigineDroit.CO_FORMATEUR, reference, a.attribueLe(), null)).then();
    }

    record Attribution(UUID attributionId, UUID coursId, UUID institutionId, String coFormateurId, String motif,
            Instant attribueLe) {
    }
}
