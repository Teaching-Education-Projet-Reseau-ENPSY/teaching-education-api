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
import com.yowyob.teachingeducation.catalogue.application.port.in.SuivreCertificationUseCase;
import com.yowyob.teachingeducation.catalogue.application.port.out.ProgressionPort;
import com.yowyob.teachingeducation.catalogue.domain.DocumentPdf;
import com.yowyob.teachingeducation.catalogue.domain.EtatEmetteur;
import com.yowyob.teachingeducation.catalogue.domain.ResultatPublie;
import com.yowyob.teachingeducation.kernel.KernelAppel;
import com.yowyob.teachingeducation.kernel.KernelClientProperties;
import com.yowyob.teachingeducation.plateforme.application.port.out.MetadonneesFichier;
import com.yowyob.teachingeducation.plateforme.application.port.out.StockageFichiersPort;
import com.yowyob.teachingeducation.shared.autorisation.application.port.in.GererAutorisationsUseCase;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.autorisation.domain.RolePlateforme;
import com.yowyob.teachingeducation.shared.securite.SecuriteConfiguration;
import com.yowyob.teachingeducation.shared.securite.SecuriteProperties;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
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

/**
 * Certification et reconnaissance (M6) sur une vraie base PostgreSQL : règle, délivrance, unicité,
 * vérification publique sans jeton (PDF, empreinte, révocation sans fuite) et badge « reconnue ».
 * Les événements de M3 et M5 sont simulés par l'entrée des abonnés ; la progression (M8) est simulée.
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "yowyob.kernel.tenant-id=" + CertificationIntegrationTest.TENANT,
    "teaching.securite.verifier-tenant=true",
    "teaching.evenements.relais-actif=false",
    "spring.task.scheduling.enabled=false"
})
class CertificationIntegrationTest {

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
    static class Doubles {
        @Bean
        @Primary
        ReactiveJwtDecoder decodeurDeTest(SecuriteProperties proprietes, KernelClientProperties kernel)
                throws JOSEException {
            NimbusReactiveJwtDecoder decodeur = NimbusReactiveJwtDecoder.withPublicKey(CLE.toRSAPublicKey()).build();
            decodeur.setJwtValidator(SecuriteConfiguration.validateurs(proprietes, kernel.tenantId()));
            return decodeur;
        }

        /** Core FILE simulé : un identifiant « pdf-… » est un PDF, les autres une vidéo. */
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
                    return Mono.just(new MetadonneesFichier(kernelFileId, null, TENANT,
                            kernelFileId.startsWith("pdf-") ? "application/pdf" : "video/mp4", 2048));
                }
            };
        }

        /** Progression simulée (M8) : seuls les apprenants « fini-… » ont terminé. */
        @Bean
        @Primary
        ProgressionPort progressionDeTest() {
            return new ProgressionPort() {
                @Override
                public Mono<Boolean> aTermine(String apprenantId, UUID coursId, Set<UUID> unites) {
                    return Mono.just(apprenantId.startsWith("fini-"));
                }

                @Override
                public Flux<String> ontTermine(UUID coursId, Set<UUID> unites) {
                    return Flux.just("fini-1", "fini-2");
                }
            };
        }
    }

    @Value("${local.server.port}")
    int port;

    @Autowired
    GererAutorisationsUseCase autorisations;

    @Autowired
    SuivreCertificationUseCase suivi;

    @Autowired
    DatabaseClient base;

    WebTestClient client;
    UUID institution;
    String formateur;

    @BeforeEach
    void preparer() {
        client = WebTestClient.bindToServer().baseUrl("http://localhost:" + port)
                .responseTimeout(Duration.ofSeconds(20)).build();
        institution = UUID.randomUUID();
        formateur = "formateur-" + UUID.randomUUID();
        autorisations.attribuer(institution, "admin-c", RoleCampus.ADMINISTRATEUR).block();
        autorisations.attribuer(institution, formateur, RoleCampus.FORMATEUR).block();
        autorisations.attribuerPlateforme("admin-p", RolePlateforme.ADMINISTRATEUR).block();
    }

    // ------------------------------------------------------------------ certification

    @Test
    void uneInstitutionVerifieeDelivreUnCertificatVerifiablePubliquementPuisLeRevoque() {
        String coursId = coursDeCampusPublie();

        Map<String, Object> regle = Map.of("attestation", true, "certificat", true, "seuil", 10,
                "programmeVersionId", "prog-1");
        campus("admin-c", client.put().uri("/api/catalogue/certification/cours/{c}/regle", coursId))
                .bodyValue(regle).exchange()
                .expectStatus().isEqualTo(422).expectBody().jsonPath("$.code").isEqualTo("EMETTEUR_NON_HABILITE");
        suivi.etatInstitution(institution, EtatEmetteur.VERIFIEE, Instant.now()).block();
        campus("admin-c", client.put().uri("/api/catalogue/certification/cours/{c}/regle", coursId))
                .bodyValue(regle).exchange()
                .expectStatus().isOk().expectBody().jsonPath("$.revision").isEqualTo(1).jsonPath("$.version").isEqualTo(1);
        campus(formateur, client.put().uri("/api/catalogue/certification/cours/{c}/regle", coursId))
                .bodyValue(regle).exchange().expectStatus().isForbidden();

        suivi.resultatPublie("resultats-publies:" + UUID.randomUUID(), new ResultatPublie(institution, "fini-1",
                "prog-1", "S1", new BigDecimal("13.25"), 30, true, Instant.now())).block();
        client.get().uri(u -> u.path("/api/catalogue/certification/cours/" + coursId + "/eligibles")
                        .queryParam("type", "CERTIFICAT_REUSSITE").build())
                .headers(h -> h.setBearerAuth(jeton("admin-c"))).header("X-Institution-Id", institution.toString())
                .exchange().expectStatus().isOk().expectBody()
                .jsonPath("$.length()").isEqualTo(1).jsonPath("$[0].apprenantId").isEqualTo("fini-1");

        Map<String, Object> emission = Map.of("type", "CERTIFICAT_REUSSITE", "titulaireId", "fini-1",
                "nomTitulaire", "Awa Ndiaye");
        Map<?, ?> document = campus("admin-c", client.post().uri("/api/catalogue/certification/cours/{c}/documents",
                coursId)).bodyValue(emission).exchange().expectStatus().isCreated()
                .expectBody(Map.class).returnResult().getResponseBody();
        String code = (String) document.get("code");
        String documentId = (String) document.get("id");
        assertThat(code).matches("[A-Z2-7]{20}");
        campus("admin-c", client.post().uri("/api/catalogue/certification/cours/{c}/documents", coursId))
                .bodyValue(emission).exchange()
                .expectStatus().isEqualTo(409).expectBody().jsonPath("$.code").isEqualTo("DOCUMENT_DEJA_DELIVRE");
        campus("admin-c", client.post().uri("/api/catalogue/certification/cours/{c}/documents", coursId))
                .bodyValue(Map.of("type", "CERTIFICAT_REUSSITE", "titulaireId", "pas-fini", "nomTitulaire", "X"))
                .exchange().expectStatus().isEqualTo(422).expectBody().jsonPath("$.code").isEqualTo("NON_ELIGIBLE");
        assertThat(base.sql("SELECT type FROM socle_evenement_sortant WHERE cle_idempotence = :c")
                .bind("c", "document-emis:" + documentId).map((row, meta) -> row.get("type", String.class)).one()
                .block()).isEqualTo("certification.document.emis");

        // vérification publique, sans jeton
        client.get().uri("/api/public/certificats/{code}", code).exchange().expectStatus().isOk().expectBody()
                .jsonPath("$.etat").isEqualTo("VALIDE")
                .jsonPath("$.titulaireNom").isEqualTo("Awa Ndiaye")
                .jsonPath("$.moyenne").isEqualTo(13.25)
                .jsonPath("$.integrite").isEqualTo("INTACTE")
                .jsonPath("$.etatEmetteur").isEqualTo("VERIFIEE");
        byte[] pdf = client.get().uri("/api/public/certificats/{code}/pdf", code).exchange().expectStatus().isOk()
                .expectHeader().contentType(MediaType.APPLICATION_PDF)
                .expectBody(byte[].class).returnResult().getResponseBody();
        assertThat(DocumentPdf.empreinte(pdf)).isEqualTo(document.get("empreinte"));
        client.post().uri("/api/public/certificats/{code}/empreinte", code).contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("empreinte", DocumentPdf.empreinte(pdf))).exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.concorde").isEqualTo(true);
        client.get().uri("/api/public/certificats/{code}", "AAAA-AAAA-AAAA-AAAA-AAAA").exchange()
                .expectStatus().isNotFound();

        // campus suspendu : la vérification reste possible et montre les deux états
        suivi.etatInstitution(institution, EtatEmetteur.SUSPENDUE, Instant.now().plusSeconds(1)).block();
        client.get().uri("/api/public/certificats/{code}", code).exchange().expectStatus().isOk().expectBody()
                .jsonPath("$.etatEmetteur").isEqualTo("SUSPENDUE")
                .jsonPath("$.etatEmetteurALEmission").isEqualTo("VERIFIEE");
        client.get().uri("/api/public/certificats/emetteurs/{i}", institution).exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.etat").isEqualTo("SUSPENDUE");

        // révocation : données minimales, plus de PDF
        campus("admin-c", client.post().uri("/api/catalogue/certification/documents/{d}/revocation", documentId))
                .bodyValue(Map.of("motif", "Fraude avérée")).exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.etat").isEqualTo("REVOQUE");
        client.get().uri("/api/public/certificats/{code}", code).exchange().expectStatus().isOk().expectBody()
                .jsonPath("$.etat").isEqualTo("REVOQUE")
                .jsonPath("$.revoqueLe").exists()
                .jsonPath("$.titulaireNom").doesNotExist()
                .jsonPath("$.formationTitre").doesNotExist();
        client.get().uri("/api/public/certificats/{code}/pdf", code).exchange().expectStatus().isNotFound();

        client.get().uri(u -> u.path("/api/catalogue/certification/documents").queryParam("etat", "REVOQUE").build())
                .headers(h -> h.setBearerAuth(jeton("admin-c"))).header("X-Institution-Id", institution.toString())
                .exchange().expectStatus().isOk().expectBody().jsonPath("$.total").isEqualTo(1);
        client.get().uri("/api/catalogue/certification/mes-documents").headers(h -> h.setBearerAuth(jeton("fini-1")))
                .exchange().expectStatus().isOk().expectBody().jsonPath("$.elements[0].id").isEqualTo(documentId);
    }

    // ------------------------------------------------------------------ reconnaissance

    @Test
    void unCoursPublicReconnuPorteLeBadgeDansLeCatalogue() {
        String vendeur = "vendeur-" + UUID.randomUUID();
        String coursId = coursPublicPublie(vendeur);
        String piece = (String) post(vendeur, "/api/plateforme/fichiers-publics", Map.of("kernelFileId",
                "pdf-" + UUID.randomUUID(), "usage", "JUSTIFICATIF", "nom", "agrement.pdf", "typeMime",
                "application/pdf", "tailleOctets", 2048)).expectStatus().isCreated()
                .expectBody(Map.class).returnResult().getResponseBody().get("id");

        Map<?, ?> demande = post(vendeur, "/api/catalogue/cours/" + coursId + "/reconnaissance",
                Map.of("justificatifs", List.of(piece))).expectStatus().isCreated()
                .expectBody(Map.class).returnResult().getResponseBody();
        post(vendeur, "/api/catalogue/cours/" + coursId + "/reconnaissance", Map.of("justificatifs", List.of(piece)))
                .expectStatus().isEqualTo(409).expectBody().jsonPath("$.code").isEqualTo("RECONNAISSANCE_EN_ATTENTE");

        client.get().uri("/api/catalogue/moderation/reconnaissances/{d}", demande.get("id"))
                .headers(h -> h.setBearerAuth(jeton("admin-p"))).exchange().expectStatus().isOk().expectBody()
                .jsonPath("$.justificatifs[0].lienLecture").value(l -> assertThat((String) l).startsWith("https://files.test/pdf-"));
        client.get().uri("/api/catalogue/moderation/reconnaissances/{d}", demande.get("id"))
                .headers(h -> h.setBearerAuth(jeton(vendeur))).exchange().expectStatus().isForbidden();
        post("admin-p", "/api/catalogue/moderation/reconnaissances/" + demande.get("id") + "/acceptation", null)
                .expectStatus().isOk().expectBody().jsonPath("$.etat").isEqualTo("ACCEPTEE");

        client.get().uri("/api/public/catalogue/cours/{c}", coursId).exchange().expectStatus().isOk().expectBody()
                .jsonPath("$.reconnue").isEqualTo(true).jsonPath("$.certifiante").isEqualTo(false);
        client.get().uri(u -> u.path("/api/public/catalogue/cours").queryParam("reconnue", true)
                        .queryParam("auteur", vendeur).build())
                .exchange().expectStatus().isOk().expectBody()
                .jsonPath("$.total").isEqualTo(1).jsonPath("$.elements[0].reconnue").isEqualTo(true);
    }

    // ------------------------------------------------------------------ aides

    private String coursDeCampusPublie() {
        String coursId = campus(formateur, client.post().uri("/api/catalogue/cours"))
                .bodyValue(Map.of("titre", "Algèbre linéaire", "diffusion", "PRIVE_CAMPUS")).exchange()
                .expectStatus().isCreated().expectBody(Map.class).returnResult().getResponseBody().get("id").toString();
        String fichier = campus(formateur, client.post().uri("/api/plateforme/fichiers"))
                .bodyValue(Map.of("kernelFileId", "kf-" + UUID.randomUUID(), "usage", "CONTENU", "nom", "cours.mp4",
                        "typeMime", "video/mp4", "tailleOctets", 2048))
                .exchange().expectStatus().isCreated().expectBody(Map.class).returnResult().getResponseBody()
                .get("id").toString();
        completer(coursId, formateur, fichier, true);
        campus(formateur, client.post().uri("/api/catalogue/cours/{c}/soumission", coursId)).exchange()
                .expectStatus().isOk();
        campus("admin-c", client.post().uri("/api/catalogue/moderation/cours/{c}/publication", coursId)).exchange()
                .expectStatus().isOk();
        return coursId;
    }

    private String coursPublicPublie(String vendeur) {
        String coursId = post(vendeur, "/api/catalogue/cours", Map.of("titre", "Cuisine " + UUID.randomUUID(),
                "diffusion", "PUBLIC_GRATUIT", "categorie", "Cuisine", "niveau", "DEBUTANT")).expectStatus()
                .isCreated().expectBody(Map.class).returnResult().getResponseBody().get("id").toString();
        String fichier = post(vendeur, "/api/plateforme/fichiers-publics", Map.of("kernelFileId",
                "kf-" + UUID.randomUUID(), "usage", "CONTENU", "nom", "intro.mp4", "typeMime", "video/mp4",
                "tailleOctets", 2048)).expectStatus().isCreated().expectBody(Map.class).returnResult()
                .getResponseBody().get("id").toString();
        completer(coursId, vendeur, fichier, false);
        post(vendeur, "/api/catalogue/cours/" + coursId + "/soumission", null).expectStatus().isOk();
        post("admin-p", "/api/catalogue/moderation/cours/" + coursId + "/publication", null).expectStatus().isOk();
        return coursId;
    }

    @SuppressWarnings("unchecked")
    private void completer(String coursId, String auteur, String fichier, boolean campus) {
        Map<String, Object> apresSection = avec(auteur, campus, client.post()
                .uri("/api/catalogue/cours/{c}/sections", coursId)).bodyValue(Map.of("titre", "Bases")).exchange()
                .expectStatus().isCreated().expectBody(Map.class).returnResult().getResponseBody();
        String sectionId = ((Map<String, Object>) ((List<?>) ((Map<String, Object>) apresSection.get("version"))
                .get("sections")).get(0)).get("id").toString();
        Map<String, Object> apresUnite = avec(auteur, campus, client.post()
                .uri("/api/catalogue/cours/{c}/sections/{s}/unites", coursId, sectionId))
                .bodyValue(Map.of("titre", "Introduction", "type", "VIDEO", "nombreElements", 10)).exchange()
                .expectStatus().isCreated().expectBody(Map.class).returnResult().getResponseBody();
        String uniteId = ((Map<String, Object>) ((List<?>) ((Map<String, Object>) ((List<?>) ((Map<String, Object>)
                apresUnite.get("version")).get("sections")).get(0)).get("unites")).get(0)).get("id").toString();
        avec(auteur, campus, client.put().uri("/api/catalogue/cours/{c}/unites/{u}/contenu", coursId, uniteId))
                .bodyValue(Map.of("fichierId", fichier)).exchange().expectStatus().isOk();
    }

    private WebTestClient.RequestBodySpec avec(String utilisateur, boolean campus,
            WebTestClient.RequestBodySpec requete) {
        return campus ? campus(utilisateur, requete)
                : requete.headers(h -> h.setBearerAuth(jeton(utilisateur))).contentType(MediaType.APPLICATION_JSON);
    }

    private WebTestClient.RequestBodySpec campus(String utilisateur, WebTestClient.RequestBodySpec requete) {
        return requete.headers(h -> h.setBearerAuth(jeton(utilisateur)))
                .header("X-Institution-Id", institution.toString()).contentType(MediaType.APPLICATION_JSON);
    }

    private WebTestClient.ResponseSpec post(String utilisateur, String chemin, Object corps) {
        WebTestClient.RequestBodySpec requete = client.post().uri(chemin)
                .headers(h -> h.setBearerAuth(jeton(utilisateur)));
        return corps == null ? requete.exchange()
                : requete.contentType(MediaType.APPLICATION_JSON).bodyValue(corps).exchange();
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
            return new RSAKeyGenerator(2048).keyID("cle-de-test-certification").generate();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }
}
