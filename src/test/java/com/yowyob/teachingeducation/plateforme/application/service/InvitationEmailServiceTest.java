package com.yowyob.teachingeducation.plateforme.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.yowyob.teachingeducation.kernel.KernelApiException;
import com.yowyob.teachingeducation.plateforme.application.port.in.EnvoyerInvitationEmailUseCase.EnvoyerInvitationEmailCommande;
import com.yowyob.teachingeducation.plateforme.application.port.in.NotifierUseCase;
import com.yowyob.teachingeducation.plateforme.application.port.out.EnvoiNotificationsPort;
import com.yowyob.teachingeducation.plateforme.domain.ModeleNotification;
import com.yowyob.teachingeducation.plateforme.domain.NotificationMetier;
import com.yowyob.teachingeducation.plateforme.domain.ResultatEnvoiInvitation;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@ExtendWith(MockitoExtension.class)
class InvitationEmailServiceTest {

    private static final UUID INSTITUTION = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final String ADMIN = "admin-institution-1";
    private static final String EMAIL = "invite@exemple.test";

    @Mock
    EnvoiNotificationsPort envoi;
    @Mock
    NotifierUseCase notifications;

    // ---------------------------------------------------------------- nominal

    @Test
    void envoyerInvitationEmail_nominalEnvoiKernelReussi() {
        when(envoi.livrerParAdresse(anyString(), any(), anyString(), any(), any()))
                .thenReturn(Mono.just("deliv-kernel-001"));

        InvitationEmailService service = new InvitationEmailService(envoi, notifications);

        StepVerifier.create(service.envoyerInvitationEmail(commande()))
                .assertNext(resultat -> {
                    assertThat(resultat).isInstanceOf(ResultatEnvoiInvitation.Succes.class);
                    ResultatEnvoiInvitation.Succes succes = (ResultatEnvoiInvitation.Succes) resultat;
                    assertThat(succes.kernelDeliveryId()).isEqualTo("deliv-kernel-001");
                    // Email masqué dans le résultat — pas d'adresse brute exposée
                    assertThat(succes.recipientMasque()).doesNotContain("invite@");
                    assertThat(succes.recipientMasque()).contains("@exemple.test");
                })
                .verifyComplete();

        verify(notifications, never()).envoyer(any());
    }

    @Test
    void envoyerInvitationEmail_utiliseModeleINVITATION_MEMBRE_pourLEnvoi() {
        when(envoi.livrerParAdresse(anyString(), any(), anyString(), any(), any()))
                .thenReturn(Mono.just("deliv-002"));

        InvitationEmailService service = new InvitationEmailService(envoi, notifications);

        StepVerifier.create(service.envoyerInvitationEmail(commande()))
                .expectNextCount(1)
                .verifyComplete();

        verify(envoi).livrerParAdresse(
                anyString(),
                argThat(m -> m == ModeleNotification.INVITATION_MEMBRE),
                anyString(), any(), any());
    }

    // ---------------------------------------------------------------- transient retry

    @Test
    void envoyerInvitationEmail_retryeSurErreur503PuisReussit() {
        // Avec Mono.defer, livrerParAdresse est rappelé à chaque tentative.
        // Premier appel → 503 (transitoire), deuxième appel → succès.
        AtomicInteger appels = new AtomicInteger(0);
        when(envoi.livrerParAdresse(anyString(), any(), anyString(), any(), any()))
                .thenAnswer(inv -> {
                    if (appels.incrementAndGet() == 1) {
                        return Mono.error(new KernelApiException(503, "Service temporairement indisponible"));
                    }
                    return Mono.just("deliv-apres-retry");
                });

        InvitationEmailService service = new InvitationEmailService(envoi, notifications);

        StepVerifier.create(service.envoyerInvitationEmail(commande()))
                .assertNext(r -> {
                    assertThat(r).isInstanceOf(ResultatEnvoiInvitation.Succes.class);
                    assertThat(((ResultatEnvoiInvitation.Succes) r).kernelDeliveryId())
                            .isEqualTo("deliv-apres-retry");
                })
                .verifyComplete();

        assertThat(appels.get()).isEqualTo(2);
        verify(notifications, never()).envoyer(any());
    }

    @Test
    void envoyerInvitationEmail_echecDefinitifApresTentativesMax() {
        // Toutes les tentatives échouent en 503 (transitoire).
        when(envoi.livrerParAdresse(anyString(), any(), anyString(), any(), any()))
                .thenAnswer(inv -> Mono.error(new KernelApiException(503, "kernel down")));
        when(notifications.envoyer(any())).thenReturn(Mono.just(
                NotificationMetier.nouvelle(ADMIN, INSTITUTION, ModeleNotification.INVITATION_ECHEC,
                        "Échec définitif d'une invitation e-mail", "Corps alerte")));

        InvitationEmailService service = new InvitationEmailService(envoi, notifications);

        StepVerifier.create(service.envoyerInvitationEmail(commande()))
                .assertNext(r -> {
                    assertThat(r).isInstanceOf(ResultatEnvoiInvitation.Echec.class);
                    ResultatEnvoiInvitation.Echec echec = (ResultatEnvoiInvitation.Echec) r;
                    assertThat(echec.raisonSure()).isNotBlank();
                    // raison sans données sensibles
                    assertThat(echec.raisonSure()).doesNotContain("invite@");
                    assertThat(echec.recipientMasque()).contains("@exemple.test");
                })
                .verifyComplete();
    }

    // ---------------------------------------------------------------- admin alert on definitive failure

    @Test
    void echecDefinitif_alerteLAdministrateurAvecModeleINVITATION_ECHEC() {
        when(envoi.livrerParAdresse(anyString(), any(), anyString(), any(), any()))
                .thenAnswer(inv -> Mono.error(new KernelApiException(503, "indisponible")));
        when(notifications.envoyer(any())).thenReturn(Mono.just(
                NotificationMetier.nouvelle(ADMIN, INSTITUTION, ModeleNotification.INVITATION_ECHEC,
                        "Échec définitif d'une invitation e-mail", "Corps alerte")));

        InvitationEmailService service = new InvitationEmailService(envoi, notifications);

        StepVerifier.create(service.envoyerInvitationEmail(commande()))
                .expectNextCount(1)
                .verifyComplete();

        // L'alerte doit utiliser INVITATION_ECHEC et non INVITATION_MEMBRE
        verify(notifications, atLeastOnce()).envoyer(
                argThat(cmd -> cmd.modele() == ModeleNotification.INVITATION_ECHEC
                        && ADMIN.equals(cmd.destinataireId())));
    }

    @Test
    void echecDefinitif_pasDINVITATION_MEMBRE_dansLAlerte() {
        when(envoi.livrerParAdresse(anyString(), any(), anyString(), any(), any()))
                .thenAnswer(inv -> Mono.error(new KernelApiException(503, "down")));
        when(notifications.envoyer(any())).thenReturn(Mono.just(
                NotificationMetier.nouvelle(ADMIN, INSTITUTION, ModeleNotification.INVITATION_ECHEC,
                        "Échec", "Corps")));

        InvitationEmailService service = new InvitationEmailService(envoi, notifications);

        StepVerifier.create(service.envoyerInvitationEmail(commande()))
                .expectNextCount(1)
                .verifyComplete();

        verify(notifications, never()).envoyer(
                argThat(cmd -> cmd.modele() == ModeleNotification.INVITATION_MEMBRE));
    }

    @Test
    void echecDefinitif_alerteEchouee_neMasquePasLeResultatEchec() {
        when(envoi.livrerParAdresse(anyString(), any(), anyString(), any(), any()))
                .thenAnswer(inv -> Mono.error(new KernelApiException(503, "down")));
        when(notifications.envoyer(any()))
                .thenReturn(Mono.error(new RuntimeException("notification service down")));

        InvitationEmailService service = new InvitationEmailService(envoi, notifications);

        // L'erreur sur l'alerte ne doit pas remonter : on reçoit quand même un ECHEC
        StepVerifier.create(service.envoyerInvitationEmail(commande()))
                .assertNext(r -> assertThat(r).isInstanceOf(ResultatEnvoiInvitation.Echec.class))
                .verifyComplete();
    }

    // ---------------------------------------------------------------- validation

    @Test
    void envoyerInvitationEmail_adresseEmailInvalideEstRefusee() {
        InvitationEmailService service = new InvitationEmailService(envoi, notifications);

        EnvoyerInvitationEmailCommande invalide = new EnvoyerInvitationEmailCommande(
                "pasuneadressemail", INSTITUTION, ADMIN, "Titre", "Corps", Map.of());

        StepVerifier.create(service.envoyerInvitationEmail(invalide))
                .expectError(Erreurs.RequeteInvalide.class)
                .verify();

        verify(envoi, never()).livrerParAdresse(any(), any(), any(), any(), any());
    }

    @Test
    void envoyerInvitationEmail_administrateurObligatoire() {
        InvitationEmailService service = new InvitationEmailService(envoi, notifications);

        EnvoyerInvitationEmailCommande invalide = new EnvoyerInvitationEmailCommande(
                EMAIL, INSTITUTION, "", "Titre", "Corps", Map.of());

        StepVerifier.create(service.envoyerInvitationEmail(invalide))
                .expectError(Erreurs.RequeteInvalide.class)
                .verify();
    }

    @Test
    void envoyerInvitationEmail_titreObligatoire() {
        InvitationEmailService service = new InvitationEmailService(envoi, notifications);

        EnvoyerInvitationEmailCommande invalide = new EnvoyerInvitationEmailCommande(
                EMAIL, INSTITUTION, ADMIN, "   ", "Corps", Map.of());

        StepVerifier.create(service.envoyerInvitationEmail(invalide))
                .expectError(Erreurs.RequeteInvalide.class)
                .verify();
    }

    // ---------------------------------------------------------------- transient detection

    @Test
    void estTransitoire_503_504_502_sontTransitoires() {
        assertThat(InvitationEmailService.estTransitoire(new KernelApiException(503, "down"))).isTrue();
        assertThat(InvitationEmailService.estTransitoire(new KernelApiException(504, "timeout"))).isTrue();
        assertThat(InvitationEmailService.estTransitoire(new KernelApiException(502, "bad gw"))).isTrue();
    }

    @Test
    void estTransitoire_4xx_sontDefinitifs() {
        assertThat(InvitationEmailService.estTransitoire(new KernelApiException(400, "bad request"))).isFalse();
        assertThat(InvitationEmailService.estTransitoire(new KernelApiException(401, "unauth"))).isFalse();
        assertThat(InvitationEmailService.estTransitoire(new KernelApiException(422, "invalid"))).isFalse();
    }

    // ---------------------------------------------------------------- log masking

    @Test
    void masquerEmail_masqueCorrectementLaPartieLocale() {
        // "invite" = 6 chars → i + 4 étoiles + e
        assertThat(InvitationEmailService.masquerEmail("invite@exemple.test"))
                .isEqualTo("i****e@exemple.test");
        // "jean.dupont" = 11 chars → j + 9 étoiles + t
        assertThat(InvitationEmailService.masquerEmail("jean.dupont@exemple.com"))
                .isEqualTo("j*********t@exemple.com");
        // local ≤ 2 chars → tout masqué
        assertThat(InvitationEmailService.masquerEmail("ab@test.fr"))
                .isEqualTo("**@test.fr");
        assertThat(InvitationEmailService.masquerEmail("a@test.fr"))
                .isEqualTo("**@test.fr");
        // 3 chars : premier + étoile + dernier
        assertThat(InvitationEmailService.masquerEmail("abc@test.fr"))
                .isEqualTo("a*c@test.fr");
        assertThat(InvitationEmailService.masquerEmail(null)).isEqualTo("(null)");
    }

    @Test
    void masquerEmail_adresseInvalide() {
        assertThat(InvitationEmailService.masquerEmail("pasuneadresse")).isEqualTo("***");
    }

    // ---------------------------------------------------------------- no persistence

    @Test
    void envoyerInvitationEmail_aucunDepotInjecte_pasDePersistance() {
        // Le service ne prend pas de repository en constructeur — pas de compilation possible
        // si on lui injecte un EnvoiInvitationRepositoryPort. Ce test vérifie le comportement
        // nominal sans aucune persistance.
        when(envoi.livrerParAdresse(anyString(), any(), anyString(), any(), any()))
                .thenReturn(Mono.just("deliv-sans-depot"));

        InvitationEmailService service = new InvitationEmailService(envoi, notifications);

        StepVerifier.create(service.envoyerInvitationEmail(commande()))
                .assertNext(r -> assertThat(r).isInstanceOf(ResultatEnvoiInvitation.Succes.class))
                .verifyComplete();
    }

    // ---------------------------------------------------------------- helpers

    private EnvoyerInvitationEmailCommande commande() {
        return new EnvoyerInvitationEmailCommande(
                EMAIL, INSTITUTION, ADMIN, "Invitation campus", "Rejoignez-nous",
                Map.of("lienInvitation", "https://campus.test/invite/tok123"));
    }
}
