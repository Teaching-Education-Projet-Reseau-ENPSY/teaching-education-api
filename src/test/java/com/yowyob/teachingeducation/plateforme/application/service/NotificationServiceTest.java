package com.yowyob.teachingeducation.plateforme.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import com.yowyob.teachingeducation.plateforme.application.port.in.NotifierUseCase.EnvoyerNotificationCommande;
import com.yowyob.teachingeducation.plateforme.application.port.out.EnvoiNotificationsPort;
import com.yowyob.teachingeducation.plateforme.application.port.out.NotificationRepositoryPort;
import com.yowyob.teachingeducation.plateforme.domain.ModeleNotification;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import com.yowyob.teachingeducation.shared.securite.UtilisateurCourant;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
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

    @Test
    void envoyerConserveUneCopieLocaleMemeSiLeKernelEchoue() {
        NotificationService service = new NotificationService(contexte, depot, envoi);
        when(envoi.livrer(any(), any(), any(), any(), any())).thenReturn(Mono.error(new RuntimeException("kernel")));
        when(depot.enregistrer(any())).thenAnswer(inv -> Mono.just(inv.getArgument(0)));

        EnvoyerNotificationCommande cmd = new EnvoyerNotificationCommande("u2", UUID.randomUUID(),
                ModeleNotification.INVITATION_MEMBRE, "Invitation", "Rejoignez le campus", Map.of());

        StepVerifier.create(service.envoyer(cmd))
                .assertNext(n -> {
                    assertThat(n.destinataireId()).isEqualTo("u2");
                    assertThat(n.lue()).isFalse();
                    assertThat(n.modele()).isEqualTo(ModeleNotification.INVITATION_MEMBRE);
                })
                .verifyComplete();
    }

    @Test
    void marquerLueRefuseUneNotificationDUnAutreDestinataire() {
        NotificationService service = new NotificationService(contexte, depot, envoi);
        UtilisateurCourant moi = new UtilisateurCourant("u1", null, "u1", null, Set.of(), "j");
        when(contexte.utilisateur()).thenReturn(Mono.just(moi));
        when(depot.trouver(any(), eq("u1"))).thenReturn(Mono.empty());

        StepVerifier.create(service.marquerLue(UUID.randomUUID()))
                .expectError(Erreurs.RessourceIntrouvable.class)
                .verify();
    }
}
