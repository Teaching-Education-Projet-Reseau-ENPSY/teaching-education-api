package com.yowyob.teachingeducation.institutions.adapter.in.web;

import com.yowyob.teachingeducation.institutions.application.port.in.GererVerificationInstitutionUseCase;
import com.yowyob.teachingeducation.institutions.application.port.in.ConsultationInstitution;
import com.yowyob.teachingeducation.institutions.application.port.in.InscrireInstitutionUseCase;
import com.yowyob.teachingeducation.institutions.domain.DecisionVerification;
import com.yowyob.teachingeducation.institutions.domain.EtatInstitution;
import com.yowyob.teachingeducation.institutions.domain.Institution;
import com.yowyob.teachingeducation.institutions.domain.TransitionInstitution;
import com.yowyob.teachingeducation.institutions.domain.TypeInstitution;
import com.yowyob.teachingeducation.shared.web.ApiExceptionHandler;
import com.yowyob.teachingeducation.shared.web.ContrainteUnicite;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Vérifie la conformité des routes, codes HTTP, validation et format d'erreur avec {@code docs/contrats/institutions.yaml}.
 */
class InstitutionControllerTest {

    private WebTestClient client;
    private Institution modele;
    private AtomicReference<ConsultationInstitution> consultation;

    @BeforeEach
    void preparer() {
        modele = Institution.inscrire(
                "ISL", "Cameroun", "ISL-DLA", TypeInstitution.ECOLE,
                "Pr Aminatou", "contact@isl.cm", "cni-1", List.of("arrete.pdf"), true, "u1");
        consultation = new AtomicReference<>(new ConsultationInstitution.Dossier(modele));

        InscrireInstitutionUseCase inscription = new InscrireInstitutionUseCase() {
            @Override
            public Mono<Institution> inscrire(InscrireInstitutionCommande commande) {
                return Mono.just(modele);
            }

            @Override
            public Mono<Institution> completerDossier(CompleterDossierCommande commande) {
                return Mono.just(modele.completerDossier(
                        commande.pieceIdentiteRepresentantRef(), commande.piecesReferences(), commande.soumettre()));
            }

            @Override
            public Mono<ConsultationInstitution> consulter(UUID institutionId) {
                return Mono.just(consultation.get());
            }
        };

        GererVerificationInstitutionUseCase verification = new GererVerificationInstitutionUseCase() {
            @Override
            public Mono<PageReponse<Institution>> fileVerification(PageDemandee page) {
                return Mono.just(new PageReponse<>(List.of(modele), page.page(), page.taille(), 1, 1));
            }

            @Override
            public Mono<PageReponse<Institution>> lister(EtatInstitution etat, PageDemandee page) {
                return Mono.just(new PageReponse<>(List.of(modele), page.page(), page.taille(), 1, 1));
            }

            @Override
            public Mono<Institution> verifier(UUID institutionId, DecisionVerification decision, String motif) {
                return Mono.just(decision == DecisionVerification.ACCEPTER
                        ? modele.accepter("plat-1")
                        : modele.refuser("plat-1", motif));
            }

            @Override
            public Mono<Institution> suspendre(UUID institutionId, String motif) {
                return Mono.just(modele.accepter("plat-1").suspendre("plat-1", motif));
            }

            @Override
            public Mono<Institution> retablir(UUID institutionId) {
                return Mono.just(modele.accepter("plat-1").suspendre("plat-1", "test").retablir("plat-1"));
            }

            @Override
            public Mono<Institution> demanderRevocation(UUID institutionId, String motif) {
                return Mono.just(modele.accepter("plat-1").demanderRevocation("plat-1", motif));
            }

            @Override
            public Mono<Institution> confirmerRevocation(UUID institutionId, boolean confirme) {
                if (!confirme) {
                    return Mono.error(new Erreurs.RegleMetier("REVOCATION_ANNULEE", "Annulée"));
                }
                return Mono.just(modele.accepter("plat-1").demanderRevocation("plat-1", "motif")
                        .confirmerRevocation("plat-2", true));
            }

            @Override
            public Flux<TransitionInstitution> historique(UUID institutionId) {
                return Flux.just(TransitionInstitution.de(
                        modele.id(), null, EtatInstitution.EN_ATTENTE, "INSCRIPTION_SOUMISE", null, "u1"));
            }
        };

        DefaultListableBeanFactory beanFactory = new DefaultListableBeanFactory();
        client = WebTestClient.bindToController(new InstitutionController(inscription, verification))
                .controllerAdvice(new ApiExceptionHandler(beanFactory.getBeanProvider(ContrainteUnicite.class)))
                .build();
    }

    @Test
    void inscriptionRetourne201EtChampsDuContrat() {
        client.post().uri("/api/institutions")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of(
                        "nom", "ISL",
                        "pays", "Cameroun",
                        "code", "ISL-DLA",
                        "type", "ECOLE",
                        "representantLegal", "Pr Aminatou",
                        "emailInstitutionnel", "contact@isl.cm",
                        "piecesReferences", List.of("arrete.pdf")))
                .exchange()
                .expectStatus().isCreated()
                .expectBody()
                .jsonPath("$.code").isEqualTo("ISL-DLA")
                .jsonPath("$.etat").isEqualTo("EN_ATTENTE")
                .jsonPath("$.dossierComplet").isEqualTo(true)
                .jsonPath("$.badgeVerifie").isEqualTo(false);
    }

    @Test
    void consultationPubliqueNeRetourneQueLeResume() {
        consultation.set(new ConsultationInstitution.Resume("ISL", "ISL-DLA", false, "org-42"));

        client.get().uri("/api/institutions/{id}", modele.id())
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.nom").isEqualTo("ISL")
                .jsonPath("$.code").isEqualTo("ISL-DLA")
                .jsonPath("$.badgeVerifie").isEqualTo(false)
                .jsonPath("$.organisationKernelId").isEqualTo("org-42")
                .jsonPath("$.emailInstitutionnel").doesNotExist()
                .jsonPath("$.representantLegal").doesNotExist()
                .jsonPath("$.piecesReferences").doesNotExist();
    }

    @Test
    void consultationPubliqueRetourneOrganisationKernelIdNullAvantCreation() {
        consultation.set(new ConsultationInstitution.Resume("ISL", "ISL-DLA", false, null));

        client.get().uri("/api/institutions/{id}", modele.id())
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.organisationKernelId").isEqualTo(null);
    }

    @Test
    void consultationAdminRetourneLeDossierComplet() {
        client.get().uri("/api/institutions/{id}", modele.id())
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.emailInstitutionnel").isEqualTo("contact@isl.cm")
                .jsonPath("$.pieceIdentiteRepresentantRef").isEqualTo("cni-1")
                .jsonPath("$.piecesReferences[0]").isEqualTo("arrete.pdf");
    }

    @Test
    void requeteInvalideRetourne400AvecDetails() {
        client.post().uri("/api/institutions")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("nom", "", "pays", "Cameroun", "code", "C", "type", "ECOLE",
                        "representantLegal", "X", "emailInstitutionnel", "invalide"))
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.success").isEqualTo(false)
                .jsonPath("$.code").isEqualTo("REQUETE_INVALIDE")
                .jsonPath("$.details.nom").exists()
                .jsonPath("$.details.emailInstitutionnel").exists();
    }

    @Test
    void fileVerificationEtTransitionsRespectentLeContrat() {
        client.get().uri("/api/institutions/a-verifier?page=0&taille=10")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.elements[0].code").isEqualTo("ISL-DLA")
                .jsonPath("$.total").isEqualTo(1);

        client.post().uri("/api/institutions/{id}/verifier", modele.id())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("decision", "ACCEPTER"))
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.etat").isEqualTo("VERIFIEE")
                .jsonPath("$.badgeVerifie").isEqualTo(true);

        client.post().uri("/api/institutions/{id}/suspendre", modele.id())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("motif", "Contrôle"))
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.etat").isEqualTo("SUSPENDUE");

        client.post().uri("/api/institutions/{id}/retablir", modele.id())
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.etat").isEqualTo("VERIFIEE");

        client.post().uri("/api/institutions/{id}/revoquer", modele.id())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("motif", "Fermeture"))
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.revocationDemandeePar").isEqualTo("plat-1");

        client.post().uri("/api/institutions/{id}/revoquer/confirmer", modele.id())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("confirme", true))
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.etat").isEqualTo("REVOQUEE");

        client.get().uri("/api/institutions/{id}/historique", modele.id())
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$[0].action").isEqualTo("INSCRIPTION_SOUMISE");
    }
}
