package com.yowyob.teachingeducation.campus.adapter.in.evenement;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.yowyob.teachingeducation.campus.adapter.in.evenement.InscrireEtudiantSurInvitationAcceptee.InvitationAccepteeCharge;
import com.yowyob.teachingeducation.campus.application.port.out.InscriptionRepositoryPort;
import com.yowyob.teachingeducation.campus.application.port.out.ProgrammeRepositoryPort;
import com.yowyob.teachingeducation.campus.domain.Inscription;
import com.yowyob.teachingeducation.campus.domain.Programme;
import com.yowyob.teachingeducation.shared.evenement.EvenementAPublier;
import com.yowyob.teachingeducation.shared.evenement.EvenementRecu;
import com.yowyob.teachingeducation.shared.evenement.PublicationEvenements;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Mono;

class InscrireEtudiantSurInvitationAccepteeTest {

    private final UUID institutionId = UUID.randomUUID();
    private final String etudiantId = "etudiant-1";

    private EvenementRecu mockEvenement(InvitationAccepteeCharge charge) {
        EvenementRecu evenement = mock(EvenementRecu.class);
        when(evenement.charge(InvitationAccepteeCharge.class)).thenReturn(charge);
        return evenement;
    }

    private TransactionalOperator mockTx() {
        TransactionalOperator tx = mock(TransactionalOperator.class);
        when(tx.transactional(any(Mono.class))).thenAnswer(inv -> inv.getArgument(0));
        return tx;
    }

    @Test
    void ignorerProgrammeIntrouvableOuAutreInstitution() {
        ProgrammeRepositoryPort programmes = mock(ProgrammeRepositoryPort.class);
        InscriptionRepositoryPort inscriptions = mock(InscriptionRepositoryPort.class);
        PublicationEvenements evenements = mock(PublicationEvenements.class);

        UUID programmeId = UUID.randomUUID();
        when(programmes.trouver(programmeId, institutionId)).thenReturn(Mono.empty());

        InscrireEtudiantSurInvitationAcceptee abonne =
                new InscrireEtudiantSurInvitationAcceptee(programmes, inscriptions, evenements, mockTx());

        abonne.traiter(mockEvenement(new InvitationAccepteeCharge(institutionId, etudiantId, programmeId))).block();

        verify(inscriptions, never()).enregistrer(any());
        verify(evenements, never()).publier(any());
    }

    @Test
    void ignorerProgrammeNonPublie() {
        ProgrammeRepositoryPort programmes = mock(ProgrammeRepositoryPort.class);
        InscriptionRepositoryPort inscriptions = mock(InscriptionRepositoryPort.class);
        PublicationEvenements evenements = mock(PublicationEvenements.class);

        Programme brouillon = Programme.nouveau(institutionId, "Licence Info", "2026-2027");
        when(programmes.trouver(brouillon.id(), institutionId)).thenReturn(Mono.just(brouillon));

        InscrireEtudiantSurInvitationAcceptee abonne =
                new InscrireEtudiantSurInvitationAcceptee(programmes, inscriptions, evenements, mockTx());

        abonne.traiter(mockEvenement(new InvitationAccepteeCharge(institutionId, etudiantId, brouillon.id()))).block();

        verify(inscriptions, never()).enregistrer(any());
        verify(evenements, never()).publier(any());
    }

    @Test
    void nePasDupliquerSiEtudiantDejaInscrit() {
        ProgrammeRepositoryPort programmes = mock(ProgrammeRepositoryPort.class);
        InscriptionRepositoryPort inscriptions = mock(InscriptionRepositoryPort.class);
        PublicationEvenements evenements = mock(PublicationEvenements.class);

        Programme publie = Programme.nouveau(institutionId, "Licence Info", "2026-2027").publier();
        Inscription existante = Inscription.nouvelle(institutionId, etudiantId, publie.id());

        when(programmes.trouver(publie.id(), institutionId)).thenReturn(Mono.just(publie));
        when(inscriptions.trouverParEtudiantEtProgramme(institutionId, etudiantId, publie.id()))
                .thenReturn(Mono.just(existante));

        InscrireEtudiantSurInvitationAcceptee abonne =
                new InscrireEtudiantSurInvitationAcceptee(programmes, inscriptions, evenements, mockTx());

        abonne.traiter(mockEvenement(new InvitationAccepteeCharge(institutionId, etudiantId, publie.id()))).block();

        verify(inscriptions, never()).enregistrer(any());
        verify(evenements, never()).publier(any());
    }

    @Test
    void inscrireEtPublierEvenement() {
        ProgrammeRepositoryPort programmes = mock(ProgrammeRepositoryPort.class);
        InscriptionRepositoryPort inscriptions = mock(InscriptionRepositoryPort.class);
        PublicationEvenements evenements = mock(PublicationEvenements.class);

        Programme publie = Programme.nouveau(institutionId, "Licence Info", "2026-2027").publier();

        when(programmes.trouver(publie.id(), institutionId)).thenReturn(Mono.just(publie));
        when(inscriptions.trouverParEtudiantEtProgramme(institutionId, etudiantId, publie.id()))
                .thenReturn(Mono.empty());
        when(inscriptions.enregistrer(any(Inscription.class))).thenAnswer(inv -> Mono.just(inv.getArgument(0)));
        when(evenements.publier(any(EvenementAPublier.class))).thenReturn(Mono.empty());

        InscrireEtudiantSurInvitationAcceptee abonne =
                new InscrireEtudiantSurInvitationAcceptee(programmes, inscriptions, evenements, mockTx());

        abonne.traiter(mockEvenement(new InvitationAccepteeCharge(institutionId, etudiantId, publie.id()))).block();

        verify(inscriptions).enregistrer(any(Inscription.class));
        verify(evenements).publier(any(EvenementAPublier.class));
    }
}