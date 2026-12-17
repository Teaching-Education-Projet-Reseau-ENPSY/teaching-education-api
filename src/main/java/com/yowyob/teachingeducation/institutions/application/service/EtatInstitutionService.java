package com.yowyob.teachingeducation.institutions.application.service;

import com.yowyob.teachingeducation.institutions.application.port.in.LireEtatInstitutionUseCase;
import com.yowyob.teachingeducation.institutions.application.port.out.InstitutionRepositoryPort;
import com.yowyob.teachingeducation.institutions.domain.EtatInstitution;
import com.yowyob.teachingeducation.institutions.domain.Institution;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import java.util.UUID;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
public class EtatInstitutionService implements LireEtatInstitutionUseCase {

    private final InstitutionRepositoryPort depot;

    public EtatInstitutionService(InstitutionRepositoryPort depot) {
        this.depot = depot;
    }

    @Override
    public Mono<EtatInstitution> etatDe(UUID institutionId) {
        return depot.trouver(institutionId)
                .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Institution introuvable.")))
                .map(Institution::etat);
    }

    @Override
    public Mono<Boolean> estActive(UUID institutionId) {
        return depot.trouver(institutionId)
                .map(i -> i.etat() == EtatInstitution.VERIFIEE)
                .defaultIfEmpty(false);
    }

    @Override
    public Mono<Void> exigerActive(UUID institutionId) {
        return etatDe(institutionId).flatMap(etat -> {
            if (etat == EtatInstitution.VERIFIEE) {
                return Mono.empty();
            }
            String code = switch (etat) {
                case SUSPENDUE -> "INSTITUTION_SUSPENDUE";
                case REVOQUEE -> "INSTITUTION_REVOQUEE";
                default -> "INSTITUTION_NON_VERIFIEE";
            };
            return Mono.error(new Erreurs.RegleMetier(code,
                    "L'institution n'est pas active (état actuel : " + etat + ")."));
        });
    }
}
