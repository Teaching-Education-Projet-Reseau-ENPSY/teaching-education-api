package com.yowyob.teachingeducation.plateforme.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import com.yowyob.teachingeducation.kernel.KernelAppel;
import com.yowyob.teachingeducation.plateforme.application.port.in.GererFichiersUseCase.RattacherFichierCommande;
import com.yowyob.teachingeducation.plateforme.application.port.out.FichierRepositoryPort;
import com.yowyob.teachingeducation.plateforme.application.port.out.StockageFichiersPort;
import com.yowyob.teachingeducation.plateforme.domain.Fichier;
import com.yowyob.teachingeducation.plateforme.domain.UsageFichier;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.securite.ContexteInstitution;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import com.yowyob.teachingeducation.shared.securite.UtilisateurCourant;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import java.time.Duration;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@ExtendWith(MockitoExtension.class)
class FichierServiceTest {

    @Mock
    ContexteRequete contexte;
    @Mock
    FichierRepositoryPort depot;
    @Mock
    StockageFichiersPort stockage;

    FichierService service;
    UUID institutionA;
    UUID institutionB;
    UtilisateurCourant formateur;

    @BeforeEach
    void init() {
        service = new FichierService(contexte, depot, stockage);
        institutionA = UUID.randomUUID();
        institutionB = UUID.randomUUID();
        formateur = new UtilisateurCourant("formateur-a", "a@test", "formateur-a", "org", Set.of(), "jeton");
    }

    @Test
    void rattacherRefuseUnTypeNonAdmis() {
        when(contexte.institution(RoleCampus.FORMATEUR, RoleCampus.ADMINISTRATEUR))
                .thenReturn(Mono.just(new ContexteInstitution(institutionA, formateur, Set.of(RoleCampus.FORMATEUR))));

        StepVerifier.create(service.rattacher(new RattacherFichierCommande("k1", UsageFichier.JUSTIFICATIF, "x.bin",
                        "application/octet-stream", 10)))
                .expectError(Erreurs.RequeteInvalide.class)
                .verify();
    }

    @Test
    void unFichierDeAEstIntrouvableDepuisB() {
        UUID id = UUID.randomUUID();
        when(contexte.institution()).thenReturn(
                Mono.just(new ContexteInstitution(institutionB, formateur, Set.of(RoleCampus.ADMINISTRATEUR))));
        when(depot.trouver(id, institutionB)).thenReturn(Mono.empty());

        StepVerifier.create(service.consulter(id))
                .expectError(Erreurs.RessourceIntrouvable.class)
                .verify();
    }

    @Test
    void ouvrirApresControleSigneUnLienBorne() {
        Fichier fichier = Fichier.nouveau("kf", institutionA, "u1", UsageFichier.JUSTIFICATIF, "a.pdf",
                "application/pdf", 100);
        when(depot.trouver(fichier.id(), institutionA)).thenReturn(Mono.just(fichier));
        when(stockage.lienSigne(eq("kf"), any(Duration.class), eq(KernelAppel.application())))
                .thenReturn(Mono.just("https://files.example/signe"));

        StepVerifier.create(service.ouvrirApresControle(fichier.id(), institutionA, Duration.ofHours(1)))
                .assertNext(lien -> {
                    assertThat(lien.url()).isEqualTo("https://files.example/signe");
                    assertThat(lien.fichierId()).isEqualTo(fichier.id());
                })
                .verifyComplete();
    }
}
