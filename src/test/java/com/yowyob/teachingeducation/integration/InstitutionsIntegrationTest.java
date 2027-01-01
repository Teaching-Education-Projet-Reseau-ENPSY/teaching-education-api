package com.yowyob.teachingeducation.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.yowyob.teachingeducation.institutions.application.port.in.LireEtatInstitutionUseCase;
import com.yowyob.teachingeducation.institutions.application.port.out.InstitutionRepositoryPort;
import com.yowyob.teachingeducation.institutions.application.port.out.KycKernelPort;
import com.yowyob.teachingeducation.institutions.application.port.out.OrganisationKernelPort;
import com.yowyob.teachingeducation.institutions.domain.EtatInstitution;
import com.yowyob.teachingeducation.institutions.domain.Institution;
import com.yowyob.teachingeducation.institutions.domain.TransitionInstitution;
import com.yowyob.teachingeducation.institutions.domain.TypeInstitution;
import com.yowyob.teachingeducation.kernel.KernelAppel;
import com.yowyob.teachingeducation.kernel.KernelClientProperties;
import com.yowyob.teachingeducation.plateforme.application.port.out.FichierRepositoryPort;
import com.yowyob.teachingeducation.plateforme.application.port.out.EnvoiNotificationsPort;
import com.yowyob.teachingeducation.plateforme.application.port.out.MetadonneesFichier;
import com.yowyob.teachingeducation.plateforme.application.port.out.StockageFichiersPort;
import com.yowyob.teachingeducation.plateforme.domain.Fichier;
import com.yowyob.teachingeducation.plateforme.domain.CanalNotification;
import com.yowyob.teachingeducation.plateforme.domain.ModeleNotification;
import com.yowyob.teachingeducation.plateforme.domain.TicketTempsReel;
import com.yowyob.teachingeducation.plateforme.domain.UsageFichier;
import com.yowyob.teachingeducation.shared.autorisation.application.port.in.GererAutorisationsUseCase;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.autorisation.domain.RolePlateforme;
import com.yowyob.teachingeducation.shared.evenement.RelaisEvenements;
import com.yowyob.teachingeducation.shared.securite.SecuriteConfiguration;
import com.yowyob.teachingeducation.shared.securite.SecuriteProperties;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Signal;

/**
 * Tests d'intégration sur PostgreSQL réel (Testcontainers) pour le module institutions (M3) :
 * persistance R2DBC avec pièces, file paginée, historique, contraintes d'unicité (409),
 * protection du dossier et relais d'événements.
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "yowyob.kernel.tenant-id=" + InstitutionsIntegrationTest.TENANT,
    "teaching.securite.verifier-tenant=true",
    "teaching.evenements.relais-actif=false",
    "teaching.vente.mode-paiement=SIMULE",
    "spring.task.scheduling.enabled=false"
})
class InstitutionsIntegrationTest {

    static final String TENANT = "tenant-teaching-test";
    static final RSAKey CLE = genererCle();

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    @DynamicPropertySource
    static void base(DynamicPropertyRegistry registre) {
        String hote = POSTGRES.getHost() + ":" + POSTGRES.getMappedPort(5432) + "/" + POSTGRES.getDatabaseName();
        registre.add("spring.r2dbc.url", () -> "r2dbc:postgresql://" + hote);
        registre.add("spring.r2dbc.username", POSTGRES::getUsername);
        registre.add("spring.r2dbc.password", POSTGRES::getPassword);
        registre.add("spring.liquibase.url", POSTGRES::getJdbcUrl);
        registre.add("spring.liquibase.user", POSTGRES::getUsername);
        registre.add("spring.liquibase.password", POSTGRES::getPassword);
    }

    @TestConfiguration
    static class DoublesDeTest {
        @Bean
        @Primary
        ReactiveJwtDecoder decodeurDeTest(SecuriteProperties proprietes, KernelClientProperties kernel)
                throws JOSEException {
            NimbusReactiveJwtDecoder decodeur = NimbusReactiveJwtDecoder.withPublicKey(CLE.toRSAPublicKey()).build();
            decodeur.setJwtValidator(SecuriteConfiguration.validateurs(proprietes, kernel.tenantId()));
            return decodeur;
        }

        @Bean
        @Primary
        StockageFichiersPort stockageFichiersDeTest() {
            return new StockageFichiersPort() {
                @Override
                public Mono<String> lienSigne(String kernelFileId, Duration duree, KernelAppel appel) {
                    return Mono.just("https://files.test/" + kernelFileId);
                }

                @Override
                public Mono<MetadonneesFichier> metadonnees(String kernelFileId, KernelAppel appel) {
                    String proprio = kernelFileId.startsWith("autre-") ? "autre-utilisateur" : "admin-ecole";
                    return Mono.just(new MetadonneesFichier(kernelFileId, proprio, TENANT, "application/pdf", 2048));
                }
            };
        }

        @Bean
        @Primary
        KycKernelPort kycKernelDeTest() {
            return (representant, reference, appel) -> Mono.just(true);
        }

        @Bean
        @Primary
        OrganisationKernelPort organisationKernelDeTest() {
            return new OrganisationKernelPort() {
                @Override
                public Mono<String> creerOrganisation(Institution institution, KernelAppel appel) {
                    return Mono.just("org-test-" + institution.id());
                }

                @Override
                public Mono<Void> approuver(String organisationKernelId) {
                    return Mono.empty();
                }

                @Override
                public Mono<Void> refuser(String organisationKernelId, String motif) {
                    return Mono.empty();
                }

                @Override
                public Mono<Void> suspendre(String organisationKernelId, String motif) {
                    return Mono.empty();
                }

                @Override
                public Mono<Void> retablir(String organisationKernelId) {
                    return Mono.empty();
                }

                @Override
                public Mono<Void> fermer(String organisationKernelId, String motif) {
                    return Mono.empty();
                }
            };
        }

        @Bean
        @Primary
        EnvoiNotificationsPort envoiNotificationsDeTest() {
            return new EnvoiNotificationsPort() {
                @Override
                public Mono<String> livrer(String destinataireId, ModeleNotification modele, String titre, String corps,
                        Map<String, String> variables, CanalNotification canal) {
                    return Mono.just("deliv-" + destinataireId);
                }

                @Override
                public Mono<String> livrerParAdresse(String recipientAddress, ModeleNotification modele,
                        String titre, String corps, Map<String, String> variables) {
                    return Mono.just("deliv-addr-" + recipientAddress.hashCode());
                }

                @Override
                public Mono<TicketTempsReel> ticketTempsReel(KernelAppel appel, String organisationKernelId) {
                    return Mono.just(new TicketTempsReel("wss://kernel.test/realtime",
                            Instant.parse("2026-12-28T12:00:00Z")));
                }
            };
        }
    }

    @Value("${local.server.port}")
    int port;

    @Autowired
    InstitutionRepositoryPort depot;

    @Autowired
    FichierRepositoryPort fichiers;

    @Autowired
    GererAutorisationsUseCase autorisations;

    @Autowired
    LireEtatInstitutionUseCase etatInstitution;

    @Autowired
    RelaisEvenements relais;

    @Autowired
    DatabaseClient base;

    WebTestClient client;

    @BeforeEach
    void preparer() {
        client = WebTestClient.bindToServer().baseUrl("http://localhost:" + port)
                .responseTimeout(Duration.ofSeconds(20)).build();
        base.sql("TRUNCATE institutions_historique_decision, institutions_piece_verification, institutions_institution, plateforme_fichier, plateforme_notification, socle_evenement_traite, socle_evenement_sortant, autorisation_role_campus, autorisation_role_plateforme CASCADE")
                .then().block();
        autorisations.attribuerPlateforme("plat-1", RolePlateforme.ADMINISTRATEUR).block();
        autorisations.attribuerPlateforme("plat-2", RolePlateforme.ADMINISTRATEUR).block();
    }

    @Test
    void depotPersistePiecesFilePaginneeEtHistorique() {
        Institution incomplet = Institution.inscrire(
                "École Incomplète", "Cameroun", "INC-01", TypeInstitution.ECOLE,
                "M. X", "inc@test.cm", null, List.of(), false, "u1");
        Institution premier = Institution.inscrire(
                "École Un", "Cameroun", "EC-01", TypeInstitution.ECOLE,
                "Pr A", "ec1@test.cm", "cni-1", List.of("piece-a", "piece-b"), true, "u1");
        Institution deuxieme = Institution.inscrire(
                "École Deux", "Cameroun", "EC-02", TypeInstitution.UNIVERSITE,
                "Pr B", "ec2@test.cm", "cni-2", List.of("piece-c"), true, "u2");

        depot.creer(incomplet).block();
        depot.creer(premier).block();
        depot.creer(deuxieme).block();
        depot.enregistrerTransition(TransitionInstitution.de(
                premier.id(), null, EtatInstitution.EN_ATTENTE, "INSCRIPTION_SOUMISE", null, "u1")).block();

        Institution relue = depot.trouver(premier.id()).block();
        assertThat(relue).isNotNull();
        assertThat(relue.piecesReferences()).containsExactlyInAnyOrder("piece-a", "piece-b");

        assertThat(depot.compterFileEnAttente().block()).isEqualTo(2L);
        List<Institution> page0 = depot.fileEnAttente(PageDemandee.de(0, 1)).collectList().block();
        List<Institution> page1 = depot.fileEnAttente(PageDemandee.de(1, 1)).collectList().block();
        assertThat(page0).extracting(Institution::code).containsExactly("EC-01");
        assertThat(page1).extracting(Institution::code).containsExactly("EC-02");

        assertThat(depot.historique(premier.id()).collectList().block())
                .extracting(TransitionInstitution::action)
                .containsExactly("INSCRIPTION_SOUMISE");
    }

    @Test
    void decisionsSimultaneesNePeuventPasEcraserLePremierEtat() {
        Institution enAttente = Institution.inscrire(
                "École Un", "Cameroun", "EC-01", TypeInstitution.ECOLE,
                "Pr A", "ec1@test.cm", "cni-1", List.of("piece-a"), true, "u1");
        depot.creer(enAttente).block();
        Institution acceptee = enAttente.accepter("plat-1");
        Institution refusee = enAttente.refuser("plat-2", "Dossier invalide");

        List<Signal<Institution>> resultats = Flux.merge(
                        Mono.defer(() -> depot.mettreAJourSiEtat(
                                        acceptee, enAttente.etat(), enAttente.modifieeLe()))
                                .materialize(),
                        Mono.defer(() -> depot.mettreAJourSiEtat(
                                        refusee, enAttente.etat(), enAttente.modifieeLe()))
                                .materialize())
                .collectList()
                .block();

        assertThat(resultats).hasSize(2);
        assertThat(resultats.stream().filter(Signal::isOnNext)).hasSize(1);
        assertThat(resultats.stream().filter(Signal::isOnError))
                .singleElement()
                .satisfies(signal -> assertThat(signal.getThrowable())
                        .isInstanceOfSatisfying(Erreurs.Conflit.class, conflit ->
                                assertThat(conflit.code()).isEqualTo("ETAT_MODIFIE")));
        assertThat(depot.trouver(enAttente.id()).block().etat())
                .isIn(EtatInstitution.VERIFIEE, EtatInstitution.REFUSEE);
    }

    @Test
    void memePieceNePeutPasEtreRattacheeDeuxFoisSimultanement() {
        Fichier sansInstitution = Fichier.nouveau(
                "kernel-file", null, "admin-ecole", UsageFichier.JUSTIFICATIF,
                "piece.pdf", "application/pdf", 2048);
        fichiers.enregistrer(sansInstitution).block();
        UUID premiereInstitution = UUID.randomUUID();
        UUID deuxiemeInstitution = UUID.randomUUID();

        List<Signal<Fichier>> resultats = Flux.merge(
                        Mono.defer(() -> fichiers.rattacherInstitution(sansInstitution.rattacherA(premiereInstitution)))
                                .materialize(),
                        Mono.defer(() -> fichiers.rattacherInstitution(sansInstitution.rattacherA(deuxiemeInstitution)))
                                .materialize())
                .collectList()
                .block();

        assertThat(resultats).hasSize(2);
        assertThat(resultats.stream().filter(Signal::isOnNext)).hasSize(1);
        assertThat(resultats.stream().filter(Signal::isOnError))
                .singleElement()
                .satisfies(signal -> assertThat(signal.getThrowable())
                        .isInstanceOfSatisfying(Erreurs.Conflit.class, conflit ->
                                assertThat(conflit.code()).isEqualTo("FICHIER_DEJA_RATTACHE")));
    }

    @Test
    void parcoursCompletApiProtectionDossierUniciteEtEvenements() {
        String fichierAutre = rattacherJustificatif("autre-utilisateur", "autre-fichier");
        // 1. Pièce d'un autre utilisateur refusée (403)
        client.post().uri("/api/institutions")
                .headers(h -> h.setBearerAuth(jeton("admin-ecole")))
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of(
                        "nom", "Institut Littoral",
                        "pays", "Cameroun",
                        "code", "ISL-DLA",
                        "type", "ECOLE",
                        "representantLegal", "Pr Aminatou",
                        "emailInstitutionnel", "contact@isl.cm",
                        "piecesReferences", List.of(fichierAutre)))
                .exchange()
                .expectStatus().isForbidden();

        String pieceIdentite = rattacherJustificatif("admin-ecole", "k-cni-1");
        String arrete = rattacherJustificatif("admin-ecole", "k-arrete-1");

        // 2. Inscription nominale (201)
        Map<?, ?> creee = client.post().uri("/api/institutions")
                .headers(h -> h.setBearerAuth(jeton("admin-ecole")))
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of(
                        "nom", "Institut Littoral",
                        "pays", "Cameroun",
                        "code", "ISL-DLA",
                        "type", "ECOLE",
                        "representantLegal", "Pr Aminatou",
                        "emailInstitutionnel", "contact@isl.cm",
                        "pieceIdentiteRepresentantRef", pieceIdentite,
                        "piecesReferences", List.of(arrete)))
                .exchange()
                .expectStatus().isCreated()
                .expectBody(Map.class).returnResult().getResponseBody();
        UUID id = UUID.fromString(creee.get("id").toString());
        client.get().uri("/api/institutions/{id}", id)
                .headers(h -> h.setBearerAuth(jeton("admin-ecole")))
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.emailInstitutionnel").isEqualTo("contact@isl.cm")
                .jsonPath("$.pieceIdentiteRepresentantRef").isEqualTo("k-cni-1")
                .jsonPath("$.piecesReferences[0]").isEqualTo("k-arrete-1");

        // 3. Doublon code -> 409 CODE_INSTITUTION_DEJA_UTILISE
        client.post().uri("/api/institutions")
                .headers(h -> h.setBearerAuth(jeton("admin-ecole")))
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of(
                        "nom", "Autre",
                        "pays", "Cameroun",
                        "code", "ISL-DLA",
                        "type", "ECOLE",
                        "representantLegal", "Pr B",
                        "emailInstitutionnel", "autre@isl.cm",
                        "piecesReferences", List.of("k-autre-doc")))
                .exchange()
                .expectStatus().isEqualTo(HttpStatus.CONFLICT)
                .expectBody().jsonPath("$.code").isEqualTo("CODE_INSTITUTION_DEJA_UTILISE");

        // 4. Relais d'événements -> notification envoyée à l'admin plateforme
        relais.relayer().block();
        Long notifsAdmin = base.sql("SELECT count(*) FROM plateforme_notification WHERE destinataire_id = 'plat-1'")
                .map((row, meta) -> row.get(0, Long.class)).one().block();
        assertThat(notifsAdmin).isEqualTo(1L);

        // 5. Étudiant ne voit que la vue courte et n'a pas accès à l'historique
        autorisations.attribuer(id, "etudiant-1", RoleCampus.ETUDIANT).block();
        client.get().uri("/api/institutions/{id}", id)
                .headers(h -> h.setBearerAuth(jeton("etudiant-1")))
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.nom").isEqualTo("Institut Littoral")
                .jsonPath("$.emailInstitutionnel").doesNotExist()
                .jsonPath("$.piecesReferences").doesNotExist();

        client.get().uri("/api/institutions/{id}/historique", id)
                .headers(h -> h.setBearerAuth(jeton("etudiant-1")))
                .exchange()
                .expectStatus().isForbidden();

        // 6. Vérification puis suspension puis rétablissement puis révocation
        client.post().uri("/api/institutions/{id}/verifier", id)
                .headers(h -> h.setBearerAuth(jeton("plat-1")))
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("decision", "ACCEPTER"))
                .exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.etat").isEqualTo("VERIFIEE");

        assertThat(etatInstitution.estActive(id).block()).isTrue();

        client.post().uri("/api/institutions/{id}/suspendre", id)
                .headers(h -> h.setBearerAuth(jeton("plat-1")))
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("motif", "Audit"))
                .exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.etat").isEqualTo("SUSPENDUE");

        assertThat(etatInstitution.estActive(id).block()).isFalse();

        // 7. Isolation inter-institutions (RNF-06) : un admin d'une autre institution ne voit ni les
        // pièces ni l'historique de cette institution, même avec X-Institution-Id forgé.
        UUID autreInstitution = UUID.randomUUID();
        autorisations.attribuer(autreInstitution, "admin-autre-inst", RoleCampus.ADMINISTRATEUR).block();
        client.get().uri("/api/institutions/{id}", id)
                .headers(h -> {
                    h.setBearerAuth(jeton("admin-autre-inst"));
                    h.set("X-Institution-Id", id.toString());
                })
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.nom").isEqualTo("Institut Littoral")
                .jsonPath("$.emailInstitutionnel").doesNotExist()
                .jsonPath("$.piecesReferences").doesNotExist();
        client.get().uri("/api/institutions/{id}/historique", id)
                .headers(h -> {
                    h.setBearerAuth(jeton("admin-autre-inst"));
                    h.set("X-Institution-Id", id.toString());
                })
                .exchange()
                .expectStatus().isForbidden();
    }

    private String rattacherJustificatif(String proprietaire, String kernelFileId) {
        Map<?, ?> fichier = client.post().uri("/api/plateforme/fichiers-publics")
                .headers(h -> h.setBearerAuth(jeton(proprietaire)))
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of(
                        "kernelFileId", kernelFileId,
                        "usage", "JUSTIFICATIF",
                        "nom", "piece.pdf",
                        "typeMime", "application/pdf",
                        "tailleOctets", 2048))
                .exchange()
                .expectStatus().isCreated()
                .expectBody(Map.class).returnResult().getResponseBody();
        return fichier.get("kernelFileId").toString();
    }

    private static String jeton(String utilisateur) {
        try {
            Instant maintenant = Instant.now();
            JWTClaimsSet claims = new JWTClaimsSet.Builder()
                    .issuer("kernel-core")
                    .subject(utilisateur)
                    .issueTime(Date.from(maintenant))
                    .expirationTime(Date.from(maintenant.plusSeconds(600)))
                    .claim("tenantId", TENANT)
                    .claim("preferredUsername", utilisateur)
                    .claim("email", utilisateur + "@exemple.test")
                    .claim("permissions", List.of())
                    .build();
            SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(CLE.getKeyID()).build(), claims);
            jwt.sign(new RSASSASigner(CLE));
            return jwt.serialize();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    private static RSAKey genererCle() {
        try {
            return new RSAKeyGenerator(2048).keyID("cle-inst-test").generate();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }
}
