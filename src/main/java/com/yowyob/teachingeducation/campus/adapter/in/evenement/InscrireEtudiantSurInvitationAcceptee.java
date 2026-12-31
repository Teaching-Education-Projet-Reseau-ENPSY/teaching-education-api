package com.yowyob.teachingeducation.campus.adapter.in.evenement;

import com.yowyob.teachingeducation.campus.application.port.out.ProgrammeRepositoryPort;
import com.yowyob.teachingeducation.campus.application.service.InscriptionService;
import com.yowyob.teachingeducation.campus.domain.EtatProgramme;
import com.yowyob.teachingeducation.plateforme.application.port.in.NotifierUseCase;
import com.yowyob.teachingeducation.plateforme.application.port.in.NotifierUseCase.EnvoyerNotificationCommande;
import com.yowyob.teachingeducation.plateforme.domain.ModeleNotification;
import com.yowyob.teachingeducation.shared.autorisation.application.port.in.GererAutorisationsUseCase;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.evenement.AbonneEvenement;
import com.yowyob.teachingeducation.shared.evenement.EvenementRecu;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * Inscrit automatiquement un étudiant à une version de programme lorsque
 * son invitation est acceptée (événement émis par le module institutions).
 */
@Component
class InscrireEtudiantSurInvitationAcceptee implements AbonneEvenement {

    public static final String TYPE_EVENEMENT = "institutions.invitation.acceptee";
    private static final Logger log = LoggerFactory.getLogger(InscrireEtudiantSurInvitationAcceptee.class);
    private static final String TITRE_ECHEC = "Inscription manuelle requise";

    private final ProgrammeRepositoryPort programmes;
    private final InscriptionService inscriptionService;
    private final GererAutorisationsUseCase autorisations;
    private final NotifierUseCase notifier;

    InscrireEtudiantSurInvitationAcceptee(
            ProgrammeRepositoryPort programmes,
            InscriptionService inscriptionService,
            GererAutorisationsUseCase autorisations,
            NotifierUseCase notifier) {
        this.programmes = programmes;
        this.inscriptionService = inscriptionService;
        this.autorisations = autorisations;
        this.notifier = notifier;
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
        if (!"ETUDIANT".equals(charge.role())) {
            return Mono.empty();
        }
        if (charge.institutionId() == null || charge.programmeVersionId() == null
                || charge.utilisateurId() == null || charge.utilisateurId().isBlank()) {
            return Mono.empty();
        }
        String etudiantId = charge.utilisateurId().trim();
        return programmes.trouver(charge.programmeVersionId(), charge.institutionId())
                .switchIfEmpty(Mono.defer(() -> {
                    log.warn(
                            "Invitation acceptée ({}) : programme {} introuvable pour l'institution {} (étudiant {}). Action manuelle requise.",
                            charge.invitationId(), charge.programmeVersionId(), charge.institutionId(), etudiantId);
                    return notifierAdministrateurs(
                            charge.institutionId(),
                            etudiantId,
                            charge.programmeVersionId(),
                            "introuvable").then(Mono.empty());
                }))
                .flatMap(programme -> {
                    if (programme.etat() != EtatProgramme.PUBLIE) {
                        log.warn(
                                "Invitation acceptée ({}) : programme {} non publié ({}) pour l'institution {} (étudiant {}). Action manuelle requise.",
                                charge.invitationId(), programme.id(), programme.etat(), charge.institutionId(), etudiantId);
                        return notifierAdministrateurs(
                                charge.institutionId(),
                                etudiantId,
                                programme.id(),
                                "non publié (" + programme.etat() + ")");
                    }
                    return inscriptionService.inscrire(charge.institutionId(), etudiantId, programme.id())
                            .then();
                });
    }

    private Mono<Void> notifierAdministrateurs(
            UUID institutionId, String etudiantId, UUID programmeId, String raison) {
        String corps = "L'étudiant " + etudiantId
                + " a accepté son invitation, mais n'a pas pu être inscrit automatiquement : le programme "
                + programmeId + " est " + raison + ". Veuillez l'inscrire manuellement.";
        Map<String, String> variables = Map.of(
                "etudiantId", etudiantId,
                "programmeId", programmeId.toString(),
                "raison", raison);

        return autorisations.utilisateursAyant(institutionId, RoleCampus.ADMINISTRATEUR)
                .concatMap(adminId -> notifier.envoyer(new EnvoyerNotificationCommande(
                                adminId,
                                institutionId,
                                ModeleNotification.INVITATION_ECHEC,
                                TITRE_ECHEC,
                                corps,
                                variables))
                        .onErrorResume(e -> {
                            log.warn("Échec notification admin {} pour l'étudiant {} : {}",
                                    adminId, etudiantId, e.getMessage());
                            return Mono.empty();
                        }))
                .then();
    }

    record InvitationAccepteeCharge(
            UUID invitationId,
            UUID institutionId,
            String utilisateurId,
            String role,
            UUID programmeVersionId) {
    }
}