package com.yowyob.teachingeducation.catalogue.adapter.in.evenement;

import com.yowyob.teachingeducation.catalogue.application.port.in.SuivreCertificationUseCase;
import com.yowyob.teachingeducation.catalogue.domain.ResultatPublie;
import com.yowyob.teachingeducation.shared.evenement.AbonneEvenement;
import com.yowyob.teachingeducation.shared.evenement.EvenementRecu;
import java.math.BigDecimal;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/** Résultats publiés par M5 (contrat M5/M6) : conditions des certificats de réussite. */
@Component
class ResultatsAbonne implements AbonneEvenement {

    static final String PUBLIES = "evaluation.resultats.publies";

    private final SuivreCertificationUseCase suivi;

    ResultatsAbonne(SuivreCertificationUseCase suivi) {
        this.suivi = suivi;
    }

    @Override
    public String nom() {
        return "catalogue.resultats-pour-certificats";
    }

    @Override
    public Set<String> types() {
        return Set.of(PUBLIES);
    }

    @Override
    public Mono<Void> traiter(EvenementRecu evenement) {
        Resultats r = evenement.charge(Resultats.class);
        UUID institution = r.institutionId() != null ? r.institutionId() : evenement.institutionId();
        if (institution == null || r.etudiantId() == null || r.programmeVersionId() == null || r.moyenne() == null) {
            return Mono.empty();
        }
        return suivi.resultatPublie(evenement.cleIdempotence(), new ResultatPublie(institution, r.etudiantId(),
                r.programmeVersionId(), r.semestreId(), r.moyenne(), r.creditsAcquis(), Boolean.TRUE.equals(r.valide()),
                evenement.creeLe()));
    }

    record Resultats(UUID institutionId, String etudiantId, String programmeVersionId, String semestreId,
            BigDecimal moyenne, Integer creditsAcquis, Boolean valide) {
    }
}
