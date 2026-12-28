package com.yowyob.teachingeducation.catalogue.adapter.out.institutions;

import com.yowyob.teachingeducation.catalogue.application.port.out.EtatInstitutionsPort;
import com.yowyob.teachingeducation.catalogue.domain.EtatEmetteur;
import com.yowyob.teachingeducation.institutions.application.port.in.LireEtatInstitutionUseCase;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import java.util.UUID;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/** État d'une institution par le port d'entrée de M3. */
@Component
class EtatInstitutionsM3 implements EtatInstitutionsPort {

    private final LireEtatInstitutionUseCase institutions;

    EtatInstitutionsM3(LireEtatInstitutionUseCase institutions) {
        this.institutions = institutions;
    }

    @Override
    public Mono<EtatEmetteur> etat(UUID institutionId) {
        return institutions.etatDe(institutionId)
                .map(etat -> switch (etat) {
                    case VERIFIEE -> EtatEmetteur.VERIFIEE;
                    case SUSPENDUE -> EtatEmetteur.SUSPENDUE;
                    case REVOQUEE -> EtatEmetteur.REVOQUEE;
                    case EN_ATTENTE, REFUSEE -> EtatEmetteur.INCONNUE;
                })
                .onErrorResume(Erreurs.RessourceIntrouvable.class, e -> Mono.empty());
    }
}
