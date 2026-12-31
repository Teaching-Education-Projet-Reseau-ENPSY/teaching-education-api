package com.yowyob.teachingeducation.campus.adapter.in.evenement;


import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.yowyob.teachingeducation.campus.adapter.in.evenement.InscrireEtudiantSurInvitationAcceptee.InvitationAccepteeCharge;
import com.yowyob.teachingeducation.campus.application.port.out.ProgrammeRepositoryPort;
import com.yowyob.teachingeducation.campus.application.service.InscriptionService;
import com.yowyob.teachingeducation.campus.domain.Inscription;
import com.yowyob.teachingeducation.campus.domain.Programme;
import com.yowyob.teachingeducation.plateforme.application.port.in.NotifierUseCase;
import com.yowyob.teachingeducation.plateforme.application.port.in.NotifierUseCase.EnvoyerNotificationCommande;
import com.yowyob.teachingeducation.shared.autorisation.application.port.in.GererAutorisationsUseCase;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.evenement.EvenementRecu;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

class InscrireEtudiantSurInvitationAccepteeTest {

    private final UUID invitationId = UUID.randomUUID();
    private final UUID institutionId = UUID.randomUUID();
    private final String etudiantId = "etudiant-1";
    private final String adminId = "admin-1";

    private EvenementRecu mockEvenement(InvitationAccepteeCharge charge) {
        EvenementRecu evenement = mock(EvenementRecu.class);
        when(evenement.charge(InvitationAccepteeCharge.class)).thenReturn(charge);
        return evenement;
    }

    @Test
    void ignorerSiRoleNestPasEtudiant() {
        ProgrammeRepositoryPort programmes = mock(ProgrammeRepositoryPort.class);
        InscriptionService inscriptionService = mock(InscriptionService.class);
        GererAutorisationsUseCase autorisations = mock(GererAutorisationsUseCase.class);
        NotifierUseCase notifier = mock(NotifierUseCase.class);

        UUID programmeId = UUID.randomUUID();

        InscrireEtudiantSurInvitationAcceptee abonne =
                new InscrireEtudiantSurInvitationAcceptee(programmes, inscriptionService, autorisations, notifier);

        abonne.traiter(mockEvenement(
                new InvitationAccepteeCharge(invitationId, institutionId, "formateur-1", "FORMATEUR", programmeId))).block();

        verify(programmes, never()).trouver(any(), any());
        verify(inscriptionService, never()).inscrire(any(), any(), any());
        verify(notifier, never()).envoyer(any());
    }

    @Test
    void notifierAdminsSiProgrammeIntrouvableOuAutreInstitution() {
        ProgrammeRepositoryPort programmes = mock(ProgrammeRepositoryPort.class);
        InscriptionService inscriptionService = mock(InscriptionService.class);
        GererAutorisationsUseCase autorisations = mock(GererAutorisationsUseCase.class);
        NotifierUseCase notifier = mock(NotifierUseCase.class);

        UUID programmeId = UUID.randomUUID();
        when(programmes.trouver(programmeId, institutionId)).thenReturn(Mono.empty());
        when(autorisations.utilisateursAyant(institutionId, RoleCampus.ADMINISTRATEUR)).thenReturn(Flux.just(adminId));
        when(notifier.envoyer(any(EnvoyerNotificationCommande.class))).thenReturn(Mono.empty());

        InscrireEtudiantSurInvitationAcceptee abonne =
                new InscrireEtudiantSurInvitationAcceptee(programmes, inscriptionService, autorisations, notifier);

        abonne.traiter(mockEvenement(
                new InvitationAccepteeCharge(invitationId, institutionId, etudiantId, "ETUDIANT", programmeId))).block();

        verify(inscriptionService, never()).inscrire(any(), any(), any());
        verify(notifier).envoyer(any(EnvoyerNotificationCommande.class));
    }

    @Test
    void notifierAdminsSiProgrammeNonPublie() {
        ProgrammeRepositoryPort programmes = mock(ProgrammeRepositoryPort.class);
        InscriptionService inscriptionService = mock(InscriptionService.class);
        GererAutorisationsUseCase autorisations = mock(GererAutorisationsUseCase.class);
        NotifierUseCase notifier = mock(NotifierUseCase.class);

        Programme brouillon = Programme.nouveau(institutionId, "Licence Info", "2026-2027");
        when(programmes.trouver(brouillon.id(), institutionId)).thenReturn(Mono.just(brouillon));
        when(autorisations.utilisateursAyant(institutionId, RoleCampus.ADMINISTRATEUR)).thenReturn(Flux.just(adminId));
        when(notifier.envoyer(any(EnvoyerNotificationCommande.class))).thenReturn(Mono.empty());

        InscrireEtudiantSurInvitationAcceptee abonne =
                new InscrireEtudiantSurInvitationAcceptee(programmes, inscriptionService, autorisations, notifier);

        abonne.traiter(mockEvenement(
                new InvitationAccepteeCharge(invitationId, institutionId, etudiantId, "ETUDIANT", brouillon.id()))).block();

        verify(inscriptionService, never()).inscrire(any(), any(), any());
        verify(notifier).envoyer(any(EnvoyerNotificationCommande.class));
    }

    @Test
    void inscrireEtudiantSurProgrammePublie() {
        ProgrammeRepositoryPort programmes = mock(ProgrammeRepositoryPort.class);
        InscriptionService inscriptionService = mock(InscriptionService.class);
        GererAutorisationsUseCase autorisations = mock(GererAutorisationsUseCase.class);
        NotifierUseCase notifier = mock(NotifierUseCase.class);

        Programme publie = Programme.nouveau(institutionId, "Licence Info", "2026-2027").publier();
        Inscription inscription = Inscription.nouvelle(institutionId, etudiantId, publie.id());

        when(programmes.trouver(publie.id(), institutionId)).thenReturn(Mono.just(publie));
        when(inscriptionService.inscrire(institutionId, etudiantId, publie.id())).thenReturn(Mono.just(inscription));

        InscrireEtudiantSurInvitationAcceptee abonne =
                new InscrireEtudiantSurInvitationAcceptee(programmes, inscriptionService, autorisations, notifier);

        abonne.traiter(mockEvenement(
                new InvitationAccepteeCharge(invitationId, institutionId, etudiantId, "ETUDIANT", publie.id()))).block();

        verify(inscriptionService).inscrire(institutionId, etudiantId, publie.id());
        verify(notifier, never()).envoyer(any());
    }
}