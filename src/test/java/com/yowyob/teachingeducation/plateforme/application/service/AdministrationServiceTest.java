package com.yowyob.teachingeducation.plateforme.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.yowyob.teachingeducation.plateforme.PlateformeProperties;
import com.yowyob.teachingeducation.plateforme.application.port.out.JournalRepositoryPort;
import com.yowyob.teachingeducation.plateforme.application.port.out.NotificationRepositoryPort;
import com.yowyob.teachingeducation.plateforme.application.port.out.ParametreRepositoryPort;
import com.yowyob.teachingeducation.plateforme.application.port.out.SessionsKernelPort;
import com.yowyob.teachingeducation.plateforme.application.port.out.SuspensionRepositoryPort;
import com.yowyob.teachingeducation.plateforme.domain.CleParametre;
import com.yowyob.teachingeducation.plateforme.domain.Suspension;
import com.yowyob.teachingeducation.shared.securite.ConsultationSuspensionsPort;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import com.yowyob.teachingeducation.shared.securite.UtilisateurCourant;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@ExtendWith(MockitoExtension.class)
class AdministrationServiceTest {

    @Mock
    ContexteRequete contexte;
    @Mock
    SuspensionRepositoryPort suspensions;
    @Mock
    ParametreRepositoryPort parametres;
    @Mock
    JournalRepositoryPort journal;
    @Mock
    NotificationRepositoryPort notifications;
    @Mock
    SessionsKernelPort sessions;
    @Mock
    ConsultationSuspensionsPort cache;

    AdministrationService service;
    UtilisateurCourant admin;

    @BeforeEach
    void init() {
        service = new AdministrationService(contexte, suspensions, parametres, journal, notifications, sessions, cache,
                new PlateformeProperties(new BigDecimal("30"), 10_000L));
        admin = new UtilisateurCourant("admin-p", "p@test", "admin", null, Set.of(), "j");
        org.mockito.Mockito.lenient().when(contexte.administrateurPlateforme()).thenReturn(Mono.just(admin));
    }

    @Test
    void suspendreEcritLeJournal() {
        when(suspensions.activeDe("u1")).thenReturn(Mono.empty());
        when(suspensions.enregistrer(any())).thenAnswer(inv -> Mono.just(inv.getArgument(0)));
        when(sessions.revoquerSessions(any())).thenReturn(Mono.empty());
        when(journal.enregistrer(any())).thenAnswer(inv -> Mono.just(inv.getArgument(0)));

        StepVerifier.create(service.suspendre("u1", "Abus", "127.0.0.1"))
                .assertNext(s -> {
                    assertThat(s.utilisateurId()).isEqualTo("u1");
                    assertThat(s.estActive()).isTrue();
                })
                .verifyComplete();
    }

    @Test
    void motifAbsentEstRefuse() {
        StepVerifier.create(service.suspendre("u1", "  ", "127.0.0.1"))
                .expectError(Erreurs.RequeteInvalide.class)
                .verify();
    }

    @Test
    void commissionHorsPlageEstRefusee() {
        StepVerifier.create(service.enregistrerParametre(CleParametre.COMMISSION_POURCENT, "150", null, "127.0.0.1"))
                .expectError(Erreurs.RequeteInvalide.class)
                .verify();
    }

    @Test
    void uneDateDEffetPasseeEstRefusee() {
        StepVerifier.create(service.enregistrerParametre(CleParametre.COMMISSION_POURCENT, "10",
                        Instant.now().minusSeconds(60), "127.0.0.1"))
                .expectError(Erreurs.RequeteInvalide.class)
                .verify();
    }

    @Test
    void doubleSuspensionEstUnConflit() {
        Suspension existante = Suspension.nouvelle("u1", "Déjà", "admin-p");
        when(suspensions.activeDe("u1")).thenReturn(Mono.just(existante));

        StepVerifier.create(service.suspendre("u1", "Encore", "127.0.0.1"))
                .expectError(Erreurs.Conflit.class)
                .verify();
    }
}
