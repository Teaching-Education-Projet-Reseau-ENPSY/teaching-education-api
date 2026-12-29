package com.yowyob.teachingeducation.campus.adapter.in.evenement;

import com.yowyob.teachingeducation.campus.application.port.out.InscriptionRepositoryPort;
import com.yowyob.teachingeducation.campus.application.port.out.ProgrammeRepositoryPort;
import com.yowyob.teachingeducation.campus.domain.EtatProgramme;
import com.yowyob.teachingeducation.campus.domain.Inscription;
import com.yowyob.teachingeducation.shared.evenement.AbonneEvenement;
import com.yowyob.teachingeducation.shared.evenement.EvenementAPublier;
import com.yowyob.teachingeducation.shared.evenement.EvenementRecu;
import com.yowyob.teachingeducation.shared.evenement.PublicationEvenements;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Mono;

/**
 * Inscrit automatiquement un étudiant à une version de programme lorsque
 * son invitation est acceptée (événement émis par le module institutions).
 */
@Component
class InscrireEtudiantSurInvitationAcceptee implements AbonneEvenement {

    public static final String TYPE_EVENEMENT = "institutions.invitation.acceptee";
    private static final Logger log = LoggerFactory.getLogger(InscrireEtudiantSurInvitationAcceptee.class);

    private final ProgrammeRepositoryPort programmes;
    private final InscriptionRepositoryPort inscriptions;
    private final PublicationEvenements evenements;
    private final TransactionalOperator transactions;

    InscrireEtudiantSurInvitationAcceptee(
            ProgrammeRepositoryPort programmes,
            InscriptionRepositoryPort inscriptions,
            PublicationEvenements evenements,
            TransactionalOperator transactions) {
        this.programmes = programmes;
        this.inscriptions = inscriptions;
        this.evenements = evenements;
        this.transactions = transactions;
    }

    @Override
    public String nom() {
        return "campus.inscription-invitation-acceptee";
    }

    @Override
    public Set<String> types() {
        return Set.of(TYPE_EVENEMENT);
    }

    @Override
    public Mono<Void> traiter(EvenementRecu evenement) {
        InvitationAccepteeCharge charge = evenement.charge(InvitationAccepteeCharge.class);
        if (charge.institutionId() == null || charge.programmeVersionId() == null
                || charge.utilisateurId() == null || charge.utilisateurId().isBlank()) {
            return Mono.empty();
        }
        String etudiantId = charge.utilisateurId().trim();
        return programmes.trouver(charge.programmeVersionId(), charge.institutionId())
                .switchIfEmpty(Mono.fromRunnable(() -> log.warn(
                        "Invitation acceptée ignorée : programme {} introuvable pour l'institution {}.",
                        charge.programmeVersionId(), charge.institutionId())))
                .flatMap(programme -> {
                    if (programme.etat() != EtatProgramme.PUBLIE) {
                        log.warn(
                                "Invitation acceptée ignorée : programme {} non publié ({}).",
                                programme.id(), programme.etat());
                        return Mono.empty();
                    }
                    return inscriptions.trouverParEtudiantEtProgramme(
                                    charge.institutionId(), etudiantId, programme.id())
                            .switchIfEmpty(Mono.defer(() -> {
                                Inscription nouvelle = Inscription.nouvelle(
                                        charge.institutionId(), etudiantId, programme.id());
                                return transactions.transactional(
                                        inscriptions.enregistrer(nouvelle)
                                                .flatMap(saved -> evenements.publier(EvenementAPublier.de(
                                                                "campus.inscription.creee",
                                                                "inscription-creee:" + saved.id(),
                                                                charge.institutionId(),
                                                                new InscriptionCreeeCharge(
                                                                        saved.id(),
                                                                        saved.institutionId(),
                                                                        saved.etudiantId(),
                                                                        saved.programmeId())))
                                                        .thenReturn(saved)));
                            }))
                            .then();
                });
    }

    record InvitationAccepteeCharge(UUID institutionId, String utilisateurId, UUID programmeVersionId) {
    }

    record InscriptionCreeeCharge(UUID inscriptionId, UUID institutionId, String etudiantId, UUID programmeVersionId) {
    }
}