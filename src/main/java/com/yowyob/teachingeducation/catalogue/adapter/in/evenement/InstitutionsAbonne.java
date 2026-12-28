package com.yowyob.teachingeducation.catalogue.adapter.in.evenement;

import com.yowyob.teachingeducation.catalogue.application.port.in.SuivreCertificationUseCase;
import com.yowyob.teachingeducation.catalogue.domain.EtatEmetteur;
import com.yowyob.teachingeducation.shared.evenement.AbonneEvenement;
import com.yowyob.teachingeducation.shared.evenement.EvenementRecu;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * État des institutions émettrices (événements de M3, docs/evenements.md) : la certification ne
 * délivre que pour une institution vérifiée, et la vérification publique affiche son état.
 */
@Component
class InstitutionsAbonne implements AbonneEvenement {

    private static final Map<String, EtatEmetteur> ETATS = Map.of(
            "institutions.institution.verifiee", EtatEmetteur.VERIFIEE,
            "institutions.institution.retablie", EtatEmetteur.VERIFIEE,
            "institutions.institution.suspendue", EtatEmetteur.SUSPENDUE,
            "institutions.institution.revoquee", EtatEmetteur.REVOQUEE);

    private final SuivreCertificationUseCase suivi;

    InstitutionsAbonne(SuivreCertificationUseCase suivi) {
        this.suivi = suivi;
    }

    @Override
    public String nom() {
        return "catalogue.etat-des-emetteurs";
    }

    @Override
    public Set<String> types() {
        return ETATS.keySet();
    }

    @Override
    public Mono<Void> traiter(EvenementRecu evenement) {
        EtatInstitution charge = evenement.charge(EtatInstitution.class);
        UUID institution = charge.institutionId() != null ? charge.institutionId() : evenement.institutionId();
        if (institution == null) {
            return Mono.empty();
        }
        Instant depuis = charge.depuis() != null ? charge.depuis() : evenement.creeLe();
        return suivi.etatInstitution(institution, ETATS.get(evenement.type()), depuis);
    }

    /** Champs utiles de la charge ; {@code depuis} manque à {@code verifiee} (date de l'événement retenue). */
    record EtatInstitution(UUID institutionId, Instant depuis) {
    }
}
