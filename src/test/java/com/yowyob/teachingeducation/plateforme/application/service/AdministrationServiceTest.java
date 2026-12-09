package com.yowyob.teachingeducation.plateforme.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.yowyob.teachingeducation.plateforme.application.port.out.JournalRepositoryPort;
import com.yowyob.teachingeducation.plateforme.application.port.out.ParametreRepositoryPort;
import com.yowyob.teachingeducation.plateforme.application.port.out.SuspensionRepositoryPort;
import com.yowyob.teachingeducation.plateforme.domain.Suspension;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import com.yowyob.teachingeducation.shared.securite.UtilisateurCourant;
import com.yowyob.teachingeducation.shared.web.Erreurs;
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

    AdministrationService service;
    UtilisateurCourant admin;

    @BeforeEach
    void init() {
        service = new AdministrationService(contexte, suspensions, parametres, journal);
        admin = new UtilisateurCourant("admin-p", "p@test", "admin", null, Set.of(), "j");
        when(contexte.administrateurPlateforme()).thenReturn(Mono.just(admin));
    }

    @Test
    void suspendreEcritLeJournal() {
        when(suspensions.activeDe("u1")).thenReturn(Mono.empty());
        when(suspensions.enregistrer(any())).thenAnswer(inv -> Mono.just(inv.getArgument(0)));
        when(journal.enregistrer(any())).thenAnswer(inv -> Mono.just(inv.getArgument(0)));

        StepVerifier.create(service.suspendre("u1", "Abus"))
                .assertNext(s -> {
                    assertThat(s.utilisateurId()).isEqualTo("u1");
                    assertThat(s.estActive()).isTrue();
                    assertThat(s.auteurId()).isEqualTo("admin-p");
                })
                .verifyComplete();
    }

    @Test
    void doubleSuspensionEstUnConflit() {
        Suspension existante = Suspension.nouvelle("u1", "Déjà", "admin-p");
        when(suspensions.activeDe("u1")).thenReturn(Mono.just(existante));

        StepVerifier.create(service.suspendre("u1", "Encore"))
                .expectError(Erreurs.Conflit.class)
                .verify();
    }
}
