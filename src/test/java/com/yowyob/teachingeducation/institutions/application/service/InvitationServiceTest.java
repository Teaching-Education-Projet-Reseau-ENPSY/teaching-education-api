package com.yowyob.teachingeducation.institutions.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.yowyob.teachingeducation.institutions.InvitationProperties;
import com.yowyob.teachingeducation.institutions.application.port.in.GererInvitationsUseCase.InviterCommande;
import com.yowyob.teachingeducation.institutions.application.port.out.InvitationAccepteeCharge;
import com.yowyob.teachingeducation.institutions.application.port.out.InvitationRepositoryPort;
import com.yowyob.teachingeducation.institutions.application.port.out.InstitutionRepositoryPort;
import com.yowyob.teachingeducation.institutions.domain.EtatInvitation;
import com.yowyob.teachingeducation.institutions.domain.Institution;
import com.yowyob.teachingeducation.institutions.domain.Invitation;
import com.yowyob.teachingeducation.institutions.domain.JetonInvitation;
import com.yowyob.teachingeducation.institutions.domain.TypeInstitution;
import com.yowyob.teachingeducation.plateforme.application.port.in.EnvoyerInvitationEmailUseCase;
import com.yowyob.teachingeducation.plateforme.application.port.in.EnvoyerInvitationEmailUseCase.EnvoyerInvitationEmailCommande;
import com.yowyob.teachingeducation.plateforme.domain.ResultatEnvoiInvitation;
import com.yowyob.teachingeducation.shared.autorisation.application.port.in.GererAutorisationsUseCase;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.evenement.EvenementAPublier;
import com.yowyob.teachingeducation.shared.evenement.PublicationEvenements;
import com.yowyob.teachingeducation.shared.securite.ContexteInstitution;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import com.yowyob.teachingeducation.shared.securite.UtilisateurCourant;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

class InvitationServiceTest {

    private static final Instant T0 = Instant.parse("2026-12-28T12:00:00Z");

    private ContexteRequete contexte;
    private InstitutionRepositoryPort institutions;
    private InvitationRepositoryPort invitations;
    private GererAutorisationsUseCase autorisations;
    private EnvoyerInvitationEmailUseCase envoiEmail;
    private PublicationEvenements evenements;
    private TransactionalOperator transaction;
    private InvitationService service;
    private Institution institution;

    @BeforeEach
    void preparer() {
        contexte = mock(ContexteRequete.class);
        institutions = mock(InstitutionRepositoryPort.class);
        invitations = mock(InvitationRepositoryPort.class);
        autorisations = mock(GererAutorisationsUseCase.class);
        envoiEmail = mock(EnvoyerInvitationEmailUseCase.class);
        evenements = mock(PublicationEvenements.class);
        transaction = mock(TransactionalOperator.class);
        when(transaction.transactional(any(Mono.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        institution = Institution.inscrire(
                "ISL", "Cameroun", "ISL-DLA", TypeInstitution.ECOLE,
                "Pr A", "dir@isl.cm", "cni", List.of("doc.pdf"), true, "admin-1");

        service = new InvitationService(
                contexte,
                institutions,
                invitations,
                autorisations,
                envoiEmail,
                evenements,
                transaction,
                new InvitationProperties("https://teaching.test/invitation"),
                Clock.fixed(T0, ZoneOffset.UTC));
    }

    @Test
    void inviterEnvoieLeJetonEnClairSansLePersister() {
        UtilisateurCourant admin = utilisateur("admin-1", "admin@isl.cm", true);
        ContexteInstitution contexteInstitution = new ContexteInstitution(
                institution.id(), admin, Set.of(RoleCampus.ADMINISTRATEUR));
        when(contexte.institution(RoleCampus.ADMINISTRATEUR)).thenReturn(Mono.just(contexteInstitution));
        when(institutions.trouver(institution.id())).thenReturn(Mono.just(institution));
        when(invitations.existeParEmail(institution.id(), "invite@exemple.test"))
                .thenReturn(Mono.just(false));
        when(invitations.creer(any())).thenAnswer(invocation ->
                Mono.just(invocation.getArgument(0)));
        when(envoiEmail.envoyerInvitationEmail(any())).thenReturn(Mono.just(
                new ResultatEnvoiInvitation.Succes("delivery-1", "i***e@exemple.test")));
        when(invitations.marquerEnvoiReussi(any(), anyString(), any()))
                .thenReturn(Mono.empty());

        StepVerifier.create(service.inviter(new InviterCommande(
                        institution.id(), "invite@exemple.test", RoleCampus.FORMATEUR, null)))
                .assertNext(reponse -> {
                    assertThat(reponse.etat()).isEqualTo(EtatInvitation.EN_ATTENTE);
                    assertThat(reponse.echecEnvoi()).isFalse();
                })
                .verifyComplete();

        ArgumentCaptor<Invitation> invitationCaptoree = ArgumentCaptor.forClass(Invitation.class);
        verify(invitations).creer(invitationCaptoree.capture());
        ArgumentCaptor<EnvoyerInvitationEmailCommande> emailCapturee =
                ArgumentCaptor.forClass(EnvoyerInvitationEmailCommande.class);
        verify(envoiEmail).envoyerInvitationEmail(emailCapturee.capture());

        String lien = emailCapturee.getValue().variables().get("lienInvitation");
        String jeton = lien.substring(lien.lastIndexOf('/') + 1);
        assertThat(invitationCaptoree.getValue().empreinteJeton())
                .isEqualTo(JetonInvitation.empreinte(jeton));
        assertThat(invitationCaptoree.getValue().empreinteJeton()).hasSize(64);
        assertThat(invitationCaptoree.getValue().empreinteJeton()).doesNotContain(jeton);
    }

    @Test
    void inviterAnnulerPuisReinviterLeMemeEmailDoitMarcher() {
        UtilisateurCourant admin = utilisateur("admin-1", "admin@isl.cm", true);
        ContexteInstitution contexteInstitution = new ContexteInstitution(
                institution.id(), admin, Set.of(RoleCampus.ADMINISTRATEUR));
        when(contexte.institution(RoleCampus.ADMINISTRATEUR)).thenReturn(Mono.just(contexteInstitution));
        when(institutions.trouver(institution.id())).thenReturn(Mono.just(institution));
        when(invitations.existeParEmail(institution.id(), "invite@exemple.test"))
                .thenReturn(Mono.just(false));
        when(invitations.creer(any())).thenAnswer(invocation ->
                Mono.just(invocation.getArgument(0)));
        when(envoiEmail.envoyerInvitationEmail(any())).thenReturn(Mono.just(
                new ResultatEnvoiInvitation.Succes("delivery-1", "i***e@exemple.test")));
        when(invitations.marquerEnvoiReussi(any(), anyString(), any())).thenReturn(Mono.empty());

        StepVerifier.create(service.inviter(new InviterCommande(
                        institution.id(), "invite@exemple.test", RoleCampus.FORMATEUR, null)))
                .assertNext(reponse -> assertThat(reponse.etat()).isEqualTo(EtatInvitation.EN_ATTENTE))
                .verifyComplete();
        ArgumentCaptor<Invitation> invitationCapturee = ArgumentCaptor.forClass(Invitation.class);
        verify(invitations).creer(invitationCapturee.capture());
        Invitation invitation = invitationCapturee.getValue();
        when(invitations.trouver(invitation.id())).thenReturn(Mono.just(invitation));
        when(invitations.annulerSiEnAttente(invitation.id(), T0)).thenReturn(Mono.just(true));

        StepVerifier.create(service.annuler(institution.id(), invitation.id()))
                .assertNext(reponse -> assertThat(reponse.etat()).isEqualTo(EtatInvitation.ANNULEE))
                .verifyComplete();
        StepVerifier.create(service.inviter(new InviterCommande(
                        institution.id(), "invite@exemple.test", RoleCampus.FORMATEUR, null)))
                .assertNext(reponse -> assertThat(reponse.etat()).isEqualTo(EtatInvitation.EN_ATTENTE))
                .verifyComplete();
    }

    @Test
    void inviterCommeFormateurAccepterPuisReinviterCommeAdministrateurDoitMarcher() {
        UtilisateurCourant admin = utilisateur("admin-1", "admin@isl.cm", true);
        ContexteInstitution contexteInstitution = new ContexteInstitution(
                institution.id(), admin, Set.of(RoleCampus.ADMINISTRATEUR));
        when(contexte.institution(RoleCampus.ADMINISTRATEUR)).thenReturn(Mono.just(contexteInstitution));
        when(institutions.trouver(institution.id())).thenReturn(Mono.just(institution));
        when(invitations.existeParEmail(institution.id(), "invite@exemple.test"))
                .thenReturn(Mono.just(false));
        when(invitations.creer(any())).thenAnswer(invocation ->
                Mono.just(invocation.getArgument(0)));
        when(envoiEmail.envoyerInvitationEmail(any())).thenReturn(Mono.just(
                new ResultatEnvoiInvitation.Succes("delivery-1", "i***e@exemple.test")));
        when(invitations.marquerEnvoiReussi(any(), anyString(), any())).thenReturn(Mono.empty());

        StepVerifier.create(service.inviter(new InviterCommande(
                        institution.id(), "invite@exemple.test", RoleCampus.FORMATEUR, null)))
                .assertNext(reponse -> assertThat(reponse.role()).isEqualTo(RoleCampus.FORMATEUR))
                .verifyComplete();

        UtilisateurCourant membre = utilisateur("membre-1", "invite@exemple.test", true);
        when(contexte.utilisateur()).thenReturn(Mono.just(membre));
        Invitation invitation = Invitation.creer(
                institution.id(), "invite@exemple.test", RoleCampus.FORMATEUR, null,
                JetonInvitation.empreinte("jeton-formateur"), T0);
        when(invitations.trouverParEmpreinte(JetonInvitation.empreinte("jeton-formateur")))
                .thenReturn(Mono.just(invitation));
        when(invitations.accepterSiEnAttente(invitation.id(), membre.id(), T0))
                .thenReturn(Mono.just(true));
        when(autorisations.attribuer(institution.id(), membre.id(), RoleCampus.FORMATEUR))
                .thenReturn(Mono.empty());
        when(evenements.publier(any())).thenReturn(Mono.just(true));
        StepVerifier.create(service.accepter("jeton-formateur"))
                .assertNext(reponse -> assertThat(reponse.effetApplique()).isTrue())
                .verifyComplete();

        StepVerifier.create(service.inviter(new InviterCommande(
                        institution.id(), "invite@exemple.test", RoleCampus.ADMINISTRATEUR, null)))
                .assertNext(reponse -> assertThat(reponse.role()).isEqualTo(RoleCampus.ADMINISTRATEUR))
                .verifyComplete();
    }

    @Test
    void deuxInvitationsEnAttentePourLeMemeEmailDonnentUn409() {
        UtilisateurCourant admin = utilisateur("admin-1", "admin@isl.cm", true);
        ContexteInstitution contexteInstitution = new ContexteInstitution(
                institution.id(), admin, Set.of(RoleCampus.ADMINISTRATEUR));
        when(contexte.institution(RoleCampus.ADMINISTRATEUR)).thenReturn(Mono.just(contexteInstitution));
        when(institutions.trouver(institution.id())).thenReturn(Mono.just(institution));
        when(invitations.existeParEmail(institution.id(), "invite@exemple.test"))
                .thenReturn(Mono.just(true));

        StepVerifier.create(service.inviter(new InviterCommande(
                        institution.id(), "invite@exemple.test", RoleCampus.FORMATEUR, null)))
                .expectErrorSatisfies(e -> assertThat(e)
                        .isInstanceOfSatisfying(Erreurs.Conflit.class,
                                conflit -> assertThat(conflit.code())
                                        .isEqualTo("INVITATION_DEJA_EXISTANTE")))
                .verify();
    }

    @Test
    void accepterAttribueLeRolePublieLevenementEtNeRejouePasUneSecondeAcceptation() {
        UtilisateurCourant membre = utilisateur("membre-1", "invite@exemple.test", true);
        when(contexte.utilisateur()).thenReturn(Mono.just(membre));
        Invitation invitation = Invitation.creer(
                institution.id(),
                "invite@exemple.test",
                RoleCampus.ETUDIANT,
                UUID.randomUUID(),
                JetonInvitation.empreinte("jeton-1"),
                T0);
        when(invitations.trouverParEmpreinte(JetonInvitation.empreinte("jeton-1")))
                .thenReturn(Mono.just(invitation));
        when(invitations.accepterSiEnAttente(invitation.id(), membre.id(), T0))
                .thenReturn(Mono.just(true));
        when(autorisations.attribuer(institution.id(), membre.id(), RoleCampus.ETUDIANT))
                .thenReturn(Mono.empty());
        when(evenements.publier(any())).thenReturn(Mono.just(true));

        StepVerifier.create(service.accepter("jeton-1"))
                .assertNext(reponse -> {
                    assertThat(reponse.effetApplique()).isTrue();
                    assertThat(reponse.role()).isEqualTo(RoleCampus.ETUDIANT);
                })
                .verifyComplete();

        ArgumentCaptor<EvenementAPublier> evenementCapture = ArgumentCaptor.forClass(EvenementAPublier.class);
        verify(evenements).publier(evenementCapture.capture());
        assertThat(evenementCapture.getValue().type()).isEqualTo("institutions.invitation.acceptee");
        assertThat(evenementCapture.getValue().charge()).isInstanceOf(InvitationAccepteeCharge.class);
        verify(autorisations).attribuer(institution.id(), membre.id(), RoleCampus.ETUDIANT);

        Invitation acceptee = invitation.accepter(membre.id(), T0);
        when(invitations.trouverParEmpreinte(JetonInvitation.empreinte("jeton-1")))
                .thenReturn(Mono.just(acceptee));

        StepVerifier.create(service.accepter("jeton-1"))
                .assertNext(reponse -> assertThat(reponse.effetApplique()).isFalse())
                .verifyComplete();

        verifyNoMoreInteractions(autorisations);
    }

    private static UtilisateurCourant utilisateur(String id, String email, boolean emailVerifie) {
        return new UtilisateurCourant(
                id, email, emailVerifie, "nom", null, Set.of(), "jeton");
    }
}
