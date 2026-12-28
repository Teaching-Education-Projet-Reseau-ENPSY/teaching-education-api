package com.yowyob.teachingeducation.plateforme.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.yowyob.teachingeducation.institutions.application.port.in.LireOrganisationKernelInstitutionUseCase;
import com.yowyob.teachingeducation.kernel.KernelAppel;
import com.yowyob.teachingeducation.plateforme.application.port.in.NotifierUseCase.EnvoyerNotificationCommande;
import com.yowyob.teachingeducation.plateforme.application.port.out.EnvoiNotificationsPort;
import com.yowyob.teachingeducation.plateforme.application.port.out.NotificationRepositoryPort;
import com.yowyob.teachingeducation.plateforme.application.port.out.PreferenceNotificationPort;
import com.yowyob.teachingeducation.plateforme.domain.CanalNotification;
import com.yowyob.teachingeducation.plateforme.domain.EtatEnvoi;
import com.yowyob.teachingeducation.plateforme.domain.ModeleNotification;
import com.yowyob.teachingeducation.plateforme.domain.NotificationMetier;
import com.yowyob.teachingeducation.plateforme.domain.TicketTempsReel;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.securite.ContexteInstitution;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import com.yowyob.teachingeducation.shared.securite.UtilisateurCourant;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    @Mock
    ContexteRequete contexte;
    @Mock
    NotificationRepositoryPort depot;
    @Mock
    EnvoiNotificationsPort envoi;
    @Mock
    PreferenceNotificationPort preferences;
    @Mock
    LireOrganisationKernelInstitutionUseCase organisations;

    NotificationService service;

    @BeforeEach
    void init() {
        service = new NotificationService(contexte, depot, envoi, preferences, organisations);
    }

    @Test
    void unEchecDEnvoiEstConserveAvecEtatEchecOuAttente() {
        when(depot.enregistrer(any())).thenAnswer(inv -> Mono.just(inv.getArgument(0)));
        when(depot.trouver(any(), any())).thenReturn(Mono.empty());
        when(preferences.emailActif(any(), any())).thenReturn(Mono.just(true));
        when(envoi.livrer(any(), any(), any(), any(), any(), eq(CanalNotification.IN_APP)))
                .thenReturn(Mono.error(new RuntimeException("kernel down")));

        EnvoyerNotificationCommande cmd = new EnvoyerNotificationCommande("u2", UUID.randomUUID(),
                ModeleNotification.INVITATION_MEMBRE, "Invitation", "Rejoignez le campus", Map.of());

        StepVerifier.create(service.envoyer(cmd))
                .assertNext(n -> {
                    assertThat(n.etat()).isIn(EtatEnvoi.EN_ATTENTE, EtatEnvoi.ECHEC);
                    assertThat(n.erreur()).contains("kernel");
                    assertThat(n.inAppLivre()).isFalse();
                })
                .verifyComplete();
    }

    @Test
    void relanceApresEchecEmailNeRenvoiePasInApp() {
        AtomicReference<NotificationMetier> stock = new AtomicReference<>();
        when(depot.enregistrer(any())).thenAnswer(inv -> {
            NotificationMetier n = inv.getArgument(0);
            stock.set(n);
            return Mono.just(n);
        });
        when(depot.trouver(any(), any())).thenAnswer(inv -> Mono.justOrEmpty(stock.get()));
        when(preferences.emailActif(any(), any())).thenReturn(Mono.just(true));
        when(envoi.livrer(any(), any(), any(), any(), any(), eq(CanalNotification.IN_APP)))
                .thenReturn(Mono.just("in-app-1"));
        when(envoi.livrer(any(), any(), any(), any(), any(), eq(CanalNotification.EMAIL)))
                .thenReturn(Mono.error(new RuntimeException("smtp down")))
                .thenReturn(Mono.just("email-1"));

        EnvoyerNotificationCommande cmd = new EnvoyerNotificationCommande("u2", UUID.randomUUID(),
                ModeleNotification.INVITATION_MEMBRE, "Invitation", "Rejoignez le campus", Map.of());

        StepVerifier.create(service.envoyer(cmd))
                .assertNext(n -> {
                    assertThat(n.etat()).isEqualTo(EtatEnvoi.EN_ATTENTE);
                    assertThat(n.inAppLivre()).isTrue();
                    assertThat(n.emailLivre()).isFalse();
                    assertThat(n.kernelDeliveryId()).isEqualTo("in-app-1");
                })
                .verifyComplete();

        NotificationMetier enAttente = stock.get();
        StepVerifier.create(service.tenterEnvoi(enAttente))
                .assertNext(n -> {
                    assertThat(n.etat()).isEqualTo(EtatEnvoi.ENVOYEE);
                    assertThat(n.inAppLivre()).isTrue();
                    assertThat(n.emailLivre()).isTrue();
                })
                .verifyComplete();

        verify(envoi, times(1)).livrer(any(), any(), any(), any(), any(), eq(CanalNotification.IN_APP));
        verify(envoi, times(2)).livrer(any(), any(), any(), any(), any(), eq(CanalNotification.EMAIL));
    }

    @Test
    void marquerLueRefuseUneNotificationDUnAutreDestinataire() {
        UtilisateurCourant moi = new UtilisateurCourant("u1", null, "u1", null, Set.of(), "j");
        when(contexte.utilisateur()).thenReturn(Mono.just(moi));
        when(depot.trouver(any(), eq("u1"))).thenReturn(Mono.empty());

        StepVerifier.create(service.marquerLue(UUID.randomUUID()))
                .expectError(Erreurs.RessourceIntrouvable.class)
                .verify();
    }

    @Test
    void ticketTempsReelUtiliseOrganisationKernelDeLInstitution() {
        UUID institution = UUID.randomUUID();
        String organisation = "org-kernel-a";
        UtilisateurCourant moi = new UtilisateurCourant("u1", null, "u1", organisation, Set.of(), "jwt");
        when(contexte.institution()).thenReturn(Mono.just(
                new ContexteInstitution(institution, moi, Set.of(RoleCampus.ETUDIANT))));
        when(organisations.organisationKernelDe(institution)).thenReturn(Mono.just(organisation));
        when(contexte.appelKernel()).thenReturn(Mono.just(KernelAppel.utilisateur("jwt", organisation)));
        when(envoi.ticketTempsReel(any(), eq(organisation))).thenReturn(Mono.just(
                new TicketTempsReel("wss://kernel.test/ws", Instant.parse("2026-12-28T12:00:00Z"))));

        StepVerifier.create(service.ticketTempsReel())
                .assertNext(ticket -> assertThat(ticket.webSocketUrl()).isEqualTo("wss://kernel.test/ws"))
                .verifyComplete();

        verify(envoi).ticketTempsReel(any(), eq(organisation));
        verify(envoi, never()).ticketTempsReel(any(), eq(institution.toString()));
    }

    @Test
    void ticketTempsReelRefuseLeCanalDUneAutreOrganisation() {
        UUID institution = UUID.randomUUID();
        UtilisateurCourant moi = new UtilisateurCourant("u1", null, "u1", "org-session", Set.of(), "jwt");
        when(contexte.institution()).thenReturn(Mono.just(
                new ContexteInstitution(institution, moi, Set.of(RoleCampus.ETUDIANT))));
        when(organisations.organisationKernelDe(institution)).thenReturn(Mono.just("org-institution"));
        when(contexte.appelKernel()).thenReturn(Mono.just(KernelAppel.utilisateur("jwt", "org-session")));

        StepVerifier.create(service.ticketTempsReel())
                .expectError(Erreurs.AccesRefuse.class)
                .verify();

        verify(envoi, never()).ticketTempsReel(any(), any());
    }
}
