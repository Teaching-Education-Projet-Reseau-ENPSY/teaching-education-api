package com.yowyob.teachingeducation.plateforme.application.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.yowyob.teachingeducation.kernel.KernelAppel;
import com.yowyob.teachingeducation.kernel.KernelClientProperties;
import com.yowyob.teachingeducation.plateforme.application.port.in.GererFichiersUseCase.RattacherFichierCommande;
import com.yowyob.teachingeducation.plateforme.application.port.out.FichierRepositoryPort;
import com.yowyob.teachingeducation.plateforme.application.port.out.MetadonneesFichier;
import com.yowyob.teachingeducation.plateforme.application.port.out.StockageFichiersPort;
import com.yowyob.teachingeducation.plateforme.domain.Fichier;
import com.yowyob.teachingeducation.plateforme.domain.UsageFichier;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.securite.ContexteInstitution;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import com.yowyob.teachingeducation.shared.securite.UtilisateurCourant;
import com.yowyob.teachingeducation.shared.web.Erreurs;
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
    UtilisateurCourant formateur;
    UtilisateurCourant etudiant;

    @BeforeEach
    void init() {
        service = new FichierService(contexte, depot, stockage,
                new KernelClientProperties("http://k", "c", "k", "tenant"));
        institutionA = UUID.randomUUID();
        formateur = new UtilisateurCourant("formateur-a", "a@test", "formateur-a", "org", Set.of(), "jeton");
        etudiant = new UtilisateurCourant("etudiant-a", "e@test", "etudiant-a", "org", Set.of(), "jeton");
    }

    @Test
    void rattacherRefuseUnTypeNonAdmisSurLesMetadonneesReelles() {
        when(contexte.institution(RoleCampus.FORMATEUR, RoleCampus.ADMINISTRATEUR))
                .thenReturn(Mono.just(new ContexteInstitution(institutionA, formateur, Set.of(RoleCampus.FORMATEUR))));
        when(contexte.appelKernel()).thenReturn(Mono.just(KernelAppel.application()));
        when(depot.trouverParKernelFileId(any())).thenReturn(Mono.empty());
        when(stockage.metadonnees(any(), any()))
                .thenReturn(Mono.just(new MetadonneesFichier("k1", "formateur-a", "tenant", "application/octet-stream", 10)));

        StepVerifier.create(service.rattacher(new RattacherFichierCommande("k1", UsageFichier.JUSTIFICATIF, "x.bin",
                        "application/pdf", 10)))
                .expectError(Erreurs.RequeteInvalide.class)
                .verify();
    }

    @Test
    void unEtudiantNeLitPasLeFichierDUnAutre() {
        Fichier fichier = Fichier.nouveau("kf", institutionA, "formateur-a", UsageFichier.JUSTIFICATIF, "a.pdf",
                "application/pdf", 100);
        when(contexte.institution()).thenReturn(
                Mono.just(new ContexteInstitution(institutionA, etudiant, Set.of(RoleCampus.ETUDIANT))));
        when(depot.trouver(fichier.id(), institutionA)).thenReturn(Mono.just(fichier));

        StepVerifier.create(service.consulter(fichier.id()))
                .expectError(Erreurs.RessourceIntrouvable.class)
                .verify();
    }

    @Test
    void fichierPublicRefuseUnJustificatif() {
        StepVerifier.create(service.rattacherPublic(new RattacherFichierCommande("k", UsageFichier.JUSTIFICATIF, "a.pdf",
                        "application/pdf", 10)))
                .expectError(Erreurs.RequeteInvalide.class)
                .verify();
    }
}
