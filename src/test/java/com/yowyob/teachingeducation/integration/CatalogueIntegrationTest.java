package com.yowyob.teachingeducation.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.yowyob.teachingeducation.catalogue.application.port.in.ConsulterEtatCoursUseCase;
import com.yowyob.teachingeducation.catalogue.application.port.in.ConsulterEtatCoursUseCase.Etat;
import com.yowyob.teachingeducation.catalogue.application.port.in.ConsulterEtatCoursUseCase.EtatCours;
import com.yowyob.teachingeducation.kernel.KernelAppel;
import com.yowyob.teachingeducation.kernel.KernelClientProperties;
import com.yowyob.teachingeducation.plateforme.application.port.out.MetadonneesFichier;
import com.yowyob.teachingeducation.plateforme.application.port.out.StockageFichiersPort;
import com.yowyob.teachingeducation.shared.autorisation.application.port.in.GererAutorisationsUseCase;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.autorisation.domain.RolePlateforme;
import com.yowyob.teachingeducation.shared.securite.SecuriteConfiguration;
import com.yowyob.teachingeducation.shared.securite.SecuriteProperties;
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
import org.springframework.dao.DataIntegrityViolationException;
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
import com.yowyob.teachingeducation.acces.application.port.in.AccorderDroitUseCase;
import com.yowyob.teachingeducation.acces.domain.OrigineDroit;
import com.yowyob.teachingeducation.acces.domain.TypeCible;
import com.yowyob.teachingeducation.shared.evenement.RelaisEvenements;
import org.springframework.transaction.NoTransactionException;
import org.springframework.transaction.reactive.TransactionSynchronizationManager;
import reactor.core.publisher.Mono;

/**
 * Module catalogue (M6) sur une vraie base PostgreSQL : sécurité des routes, création, soumission
 * et publication d'un cours, recherche publique, événement dans la boîte d'envoi, contrôle des
 * fichiers déposés, isolation des cours de campus et contraintes du schéma.
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "yowyob.kernel.tenant-id=" + CatalogueIntegrationTest.TENANT,
    "teaching.securite.verifier-tenant=true",
    "teaching.evenements.relais-actif=false",
    "spring.task.scheduling.enabled=false"
})
class CatalogueIntegrationTest {

    /** Transaction ouverte lors de la dernière signature de lien (null : aucune signature). */
    static final java.util.concurrent.atomic.AtomicReference<Boolean> LIEN_SIGNE_EN_TRANSACTION =
            new java.util.concurrent.atomic.AtomicReference<>();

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

        /** Core FILE simulé : le propriétaire n'est pas renvoyé, le fichier est rattaché à qui le demande. */
        @Bean
        @Primary
        StockageFichiersPort stockageFichiersDeTest() {
            return new StockageFichiersPort() {
                @Override
                public Mono<String> lienSigne(String kernelFileId, Duration duree, KernelAppel appel) {
                    // note si une transaction est ouverte pendant l'appel au Kernel
                    return TransactionSynchronizationManager.forCurrentTransaction()
                            .map(TransactionSynchronizationManager::isActualTransactionActive)
                            .onErrorReturn(NoTransactionException.class, false)
                            .doOnNext(LIEN_SIGNE_EN_TRANSACTION::set)
                            .thenReturn("https://files.test/" + kernelFileId);
                }

                @Override
                public Mono<MetadonneesFichier> metadonnees(String kernelFileId, KernelAppel appel) {
                    return Mono.just(new MetadonneesFichier(kernelFileId, null, TENANT, "video/mp4", 2048));
                }
            };
        }
    }

    @Value("${local.server.port}")
    int port;

    @Autowired
    GererAutorisationsUseCase autorisations;

    @Autowired
    AccorderDroitUseCase droits;

    @Autowired
    com.yowyob.teachingeducation.catalogue.application.port.out.ProgressionPort progressionM8;

    @Autowired
    ConsulterEtatCoursUseCase etats;

    @Autowired
    RelaisEvenements relais;

    @Autowired
    DatabaseClient base;

    WebTestClient client;
    UUID institutionA;
    UUID institutionB;
    String vendeur;

    @BeforeEach
    void preparer() {
        client = WebTestClient.bindToServer().baseUrl("http://localhost:" + port)
                .responseTimeout(Duration.ofSeconds(20)).build();
        institutionA = UUID.randomUUID();
        institutionB = UUID.randomUUID();
        vendeur = "vendeur-" + UUID.randomUUID();
        autorisations.attribuer(institutionA, "admin-a", RoleCampus.ADMINISTRATEUR).block();
        autorisations.attribuer(institutionA, "formateur-a", RoleCampus.FORMATEUR).block();
        autorisations.attribuer(institutionB, "admin-b", RoleCampus.ADMINISTRATEUR).block();
        autorisations.attribuerPlateforme("admin-p", RolePlateforme.ADMINISTRATEUR).block();
    }

    // ------------------------------------------------------------------ sécurité des routes

    @Test
    void lesRoutesDuCatalogueExigentUnJeton() {
        client.get().uri("/api/catalogue/cours").exchange().expectStatus().isUnauthorized();
        client.post().uri("/api/catalogue/cours").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("titre", "x", "diffusion", "PUBLIC_GRATUIT"))
                .exchange().expectStatus().isUnauthorized();
        client.get().uri("/api/catalogue/moderation/cours").exchange().expectStatus().isUnauthorized();
    }

    @Test
    void leCatalogueEstPublicSansJeton() {
        client.get().uri("/api/public/catalogue/cours").exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.elements").isArray();
        client.get().uri("/api/public/catalogue/cours/{id}", UUID.randomUUID())
                .exchange().expectStatus().isNotFound();
    }

    // ------------------------------------------------------------------ cycle complet

    @Test
    void unCoursCreeSoumisEtPublieEntreDansLeCatalogueEtAnnonceLaPublication() {
        String titre = "Réseaux IP " + UUID.randomUUID();
        String coursId = creerCoursCompletAvecApercu(vendeur, titre);

        // pas encore publié : invisible du public
        client.get().uri("/api/public/catalogue/cours/{id}", coursId).exchange().expectStatus().isNotFound();
        assertThat(etats.etatDuCours(UUID.fromString(coursId)).block()).isNull();

        post(vendeur, "/api/catalogue/cours/" + coursId + "/soumission", null).expectStatus().isOk()
                .expectBody().jsonPath("$.version.etat").isEqualTo("EN_REVUE");
        // une version en revue n'est plus modifiable
        post(vendeur, "/api/catalogue/cours/" + coursId + "/sections", Map.of("titre", "Trop tard"))
                .expectStatus().isEqualTo(422).expectBody().jsonPath("$.code").isEqualTo("VERSION_NON_MODIFIABLE");
        // seul l'administrateur de la plateforme publie un cours public
        post(vendeur, "/api/catalogue/moderation/cours/" + coursId + "/publication", null)
                .expectStatus().isNotFound();
        post("admin-p", "/api/catalogue/moderation/cours/" + coursId + "/publication", null)
                .expectStatus().isOk().expectBody().jsonPath("$.version.etat").isEqualTo("PUBLIE");

        // fiche publique, recherche plein texte, aperçu avec lien de lecture
        client.get().uri("/api/public/catalogue/cours/{id}", coursId).exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.titre").isEqualTo(titre)
                .jsonPath("$.sections[0].unites[0].apercu").isEqualTo(true);
        client.get().uri(u -> u.path("/api/public/catalogue/cours").queryParam("q", "réseau")
                        .queryParam("taille", 100).build())
                .exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.elements[?(@.id == '" + coursId + "')]").exists();
        client.get().uri(u -> u.path("/api/public/catalogue/cours").queryParam("q", "cuisine")
                        .queryParam("diffusion", "PUBLIC_PAYANT").build())
                .exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.elements[?(@.id == '" + coursId + "')]").doesNotExist();
        Map<?, ?> fiche = client.get().uri("/api/public/catalogue/cours/{id}", coursId).exchange()
                .expectBody(Map.class).returnResult().getResponseBody();
        String uniteId = (String) ((Map<?, ?>) ((List<?>) ((Map<?, ?>) ((List<?>) fiche.get("sections")).get(0))
                .get("unites")).get(0)).get("id");
        LIEN_SIGNE_EN_TRANSACTION.set(null);
        client.get().uri("/api/public/catalogue/cours/{c}/unites/{u}/apercu", coursId, uniteId)
                .exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.lienLecture").value(lien -> assertThat((String) lien).startsWith("https://files.test/"));
        // l'aperçu ne retient aucune connexion pendant la signature du lien par le Kernel
        assertThat(LIEN_SIGNE_EN_TRANSACTION.get()).isFalse();

        // événement écrit dans la boîte d'envoi, dans la transaction de la publication
        assertThat(evenement("cours-publie:" + coursId + ":v1")).isEqualTo("catalogue.cours.publie");

        // « mes cours » le montre à son auteur
        client.get().uri("/api/catalogue/cours").headers(h -> h.setBearerAuth(jeton(vendeur)))
                .exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.elements[0].id").isEqualTo(coursId)
                .jsonPath("$.elements[0].etat").isEqualTo("PUBLIE");

        // retrait motivé : hors du catalogue, événement de retrait
        post("admin-p", "/api/catalogue/moderation/cours/" + coursId + "/retrait", Map.of("motif", "Signalement"))
                .expectStatus().isOk().expectBody().jsonPath("$.version.etat").isEqualTo("RETIRE");
        client.get().uri("/api/public/catalogue/cours/{id}", coursId).exchange().expectStatus().isNotFound();
        assertThat(evenement("cours-retire:" + coursId + ":v1")).isEqualTo("catalogue.cours.retire");
        assertThat(etats.etatDuCours(UUID.fromString(coursId)).block())
                .isEqualTo(new EtatCours(UUID.fromString(coursId), null, Etat.RETIRE, 1));

        // un cours retiré se corrige dans une nouvelle version, qui repasse par la revue
        post(vendeur, "/api/catalogue/cours/" + coursId + "/versions", null).expectStatus().isCreated()
                .expectBody().jsonPath("$.version.numero").isEqualTo(2)
                .jsonPath("$.version.etat").isEqualTo("BROUILLON");
        client.get().uri("/api/public/catalogue/cours/{id}", coursId).exchange().expectStatus().isNotFound();
        post(vendeur, "/api/catalogue/cours/" + coursId + "/soumission", null).expectStatus().isOk();
        post("admin-p", "/api/catalogue/moderation/cours/" + coursId + "/publication", null)
                .expectStatus().isOk().expectBody().jsonPath("$.version.etat").isEqualTo("PUBLIE");
        client.get().uri("/api/public/catalogue/cours/{id}", coursId).exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.version").isEqualTo(2);
        assertThat(evenement("cours-publie:" + coursId + ":v2")).isEqualTo("catalogue.cours.publie");
        assertThat(etats.etatDuCours(UUID.fromString(coursId)).block())
                .isEqualTo(new EtatCours(UUID.fromString(coursId), null, Etat.PUBLIE, 2));
    }

    @Test
    void onNeDeposePasLeFichierDUnAutre() {
        String coursId = creerCours(vendeur, "Cours " + UUID.randomUUID(), "PUBLIC_GRATUIT");
        String[] su = sectionEtVideo(vendeur, coursId);
        String fichierDAutrui = rattacherFichierPublic("autre-" + UUID.randomUUID());

        put(vendeur, "/api/catalogue/cours/" + coursId + "/unites/" + su[1] + "/contenu", Map.of("fichierId", fichierDAutrui))
                .expectStatus().isEqualTo(422).expectBody().jsonPath("$.code").isEqualTo("FICHIER_REFUSE");
    }

    // ------------------------------------------------------------------ modération et recherche

    @Test
    void laRevueSuitLOrdreDeSoumissionRefuseUneRevisionDepasseeEtSeTrace() {
        String categorie = "Cat-" + UUID.randomUUID().toString().substring(0, 8);
        String premier = creerCoursCompletAvecApercu(vendeur, "Premier " + UUID.randomUUID(), categorie, "AVANCE");
        String second = creerCoursCompletAvecApercu(vendeur, "Second " + UUID.randomUUID(), categorie, "AVANCE");
        post(vendeur, "/api/catalogue/cours/" + second + "/soumission", null).expectStatus().isOk()
                .expectBody().jsonPath("$.version.soumiseLe").exists();
        post(vendeur, "/api/catalogue/cours/" + premier + "/soumission", null).expectStatus().isOk();
        assertThat(base.sql("SELECT count(*) AS n FROM socle_evenement_sortant WHERE type = 'catalogue.revue.demandee' "
                        + "AND charge->>'coursId' = :c").bind("c", second)
                .map((row, meta) -> row.get("n", Long.class)).one().block()).isEqualTo(1L);

        // « mes cours » filtrés par état
        client.get().uri(u -> u.path("/api/catalogue/cours").queryParam("etat", "EN_REVUE").build())
                .headers(h -> h.setBearerAuth(jeton(vendeur))).exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.total").isEqualTo(2);
        client.get().uri(u -> u.path("/api/catalogue/cours").queryParam("etat", "BROUILLON").build())
                .headers(h -> h.setBearerAuth(jeton(vendeur))).exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.total").isEqualTo(0);

        // la file suit l'ordre de soumission
        Map<?, ?> file = client.get().uri(u -> u.path("/api/catalogue/moderation/cours").queryParam("taille", 100).build())
                .headers(h -> h.setBearerAuth(jeton("admin-p"))).exchange().expectStatus().isOk()
                .expectBody(Map.class).returnResult().getResponseBody();
        List<?> ids = ((List<?>) file.get("elements")).stream().map(e -> ((Map<?, ?>) e).get("id")).toList();
        assertThat(ids.indexOf(second)).isLessThan(ids.indexOf(premier)).isNotNegative();

        // révision examinée dépassée : 409, rien n'est décidé
        Map<?, ?> examen = client.get().uri("/api/catalogue/moderation/cours/{id}", premier)
                .headers(h -> h.setBearerAuth(jeton("admin-p"))).exchange().expectStatus().isOk()
                .expectBody(Map.class).returnResult().getResponseBody();
        Number revision = (Number) ((Map<?, ?>) examen.get("version")).get("revision");
        // le modérateur voit l'auteur et peut ouvrir le fichier qu'il examine
        assertThat(examen.get("auteurId")).isEqualTo(vendeur);
        assertThat(examen.get("creeLe")).isNotNull();
        Map<?, ?> contenu = (Map<?, ?>) ((Map<?, ?>) ((List<?>) ((Map<?, ?>) ((List<?>) ((Map<?, ?>) examen
                .get("version")).get("sections")).get(0)).get("unites")).get(0)).get("contenu");
        assertThat((String) contenu.get("lienLecture")).startsWith("https://files.test/");
        post("admin-p", "/api/catalogue/moderation/cours/" + premier + "/refus",
                Map.of("motif", "Trop court", "revision", revision.longValue() + 1))
                .expectStatus().isEqualTo(409).expectBody().jsonPath("$.code").isEqualTo("REVISION_DEPASSEE");
        post("admin-p", "/api/catalogue/moderation/cours/" + premier + "/refus",
                Map.of("motif", "Trop court", "revision", revision.longValue()))
                .expectStatus().isOk().expectBody().jsonPath("$.version.etat").isEqualTo("REFUSE")
                .jsonPath("$.version.soumiseLe").doesNotExist();
        post("admin-p", "/api/catalogue/moderation/cours/" + second + "/publication",
                Map.of("revision", revision.longValue() + 1000)).expectStatus().isEqualTo(409);
        post("admin-p", "/api/catalogue/moderation/cours/" + second + "/publication", null).expectStatus().isOk();

        // historique, du plus récent au plus ancien ; introuvable pour un tiers
        client.get().uri("/api/catalogue/cours/{id}/decisions", premier).headers(h -> h.setBearerAuth(jeton(vendeur)))
                .exchange().expectStatus().isOk().expectBody()
                .jsonPath("$.total").isEqualTo(2)
                .jsonPath("$.elements[0].decision").isEqualTo("REFUSEE")
                .jsonPath("$.elements[0].motif").isEqualTo("Trop court")
                .jsonPath("$.elements[0].acteurId").isEqualTo("admin-p")
                .jsonPath("$.elements[1].decision").isEqualTo("SOUMISE");
        client.get().uri("/api/catalogue/cours/{id}/decisions", premier).headers(h -> h.setBearerAuth(jeton("intrus")))
                .exchange().expectStatus().isNotFound();

        // recherche par catégorie (sans la casse) et niveau, profil de l'auteur, catégories
        client.get().uri(u -> u.path("/api/public/catalogue/cours").queryParam("categorie", categorie.toUpperCase())
                        .queryParam("niveau", "AVANCE").build())
                .exchange().expectStatus().isOk().expectBody()
                .jsonPath("$.total").isEqualTo(1)
                .jsonPath("$.elements[0].id").isEqualTo(second)
                .jsonPath("$.elements[0].categorie").isEqualTo(categorie)
                .jsonPath("$.elements[0].niveau").isEqualTo("AVANCE");
        client.get().uri(u -> u.path("/api/public/catalogue/cours").queryParam("categorie", categorie)
                        .queryParam("niveau", "DEBUTANT").build())
                .exchange().expectStatus().isOk().expectBody().jsonPath("$.total").isEqualTo(0);
        client.get().uri(u -> u.path("/api/public/catalogue/cours").queryParam("q", categorie).build())
                .exchange().expectStatus().isOk().expectBody().jsonPath("$.elements[0].id").isEqualTo(second);
        client.get().uri("/api/public/catalogue/auteurs/{a}/cours", vendeur).exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.total").isEqualTo(1).jsonPath("$.elements[0].id").isEqualTo(second);
        client.get().uri("/api/public/catalogue/categories").exchange().expectStatus().isOk()
                .expectBody().jsonPath("$[?(@.categorie == '" + categorie + "')].formations").isEqualTo(List.of(1));
        client.get().uri(u -> u.path("/api/public/catalogue/cours").queryParam("niveau", "EXPERT").build())
                .exchange().expectStatus().isBadRequest();
    }

    @Test
    void unCoursPublicSansCategorieNePeutPasEtreSoumis() {
        String coursId = post(vendeur, "/api/catalogue/cours", Map.of("titre", "Sans catégorie", "diffusion",
                "PUBLIC_GRATUIT")).expectStatus().isCreated()
                .expectBody(Map.class).returnResult().getResponseBody().get("id").toString();
        String[] su = sectionEtVideo(vendeur, coursId);
        put(vendeur, "/api/catalogue/cours/" + coursId + "/unites/" + su[1] + "/contenu",
                Map.of("fichierId", rattacherFichierPublic(vendeur))).expectStatus().isOk();

        post(vendeur, "/api/catalogue/cours/" + coursId + "/soumission", null)
                .expectStatus().isEqualTo(422).expectBody().jsonPath("$.code").isEqualTo("COURS_INCOMPLET");
        put(vendeur, "/api/catalogue/cours/" + coursId + "/descriptif", Map.of("titre", "Avec catégorie",
                "categorie", "Réseaux", "niveau", "INTERMEDIAIRE")).expectStatus().isOk()
                .expectBody().jsonPath("$.version.categorie").isEqualTo("Réseaux");
        post(vendeur, "/api/catalogue/cours/" + coursId + "/soumission", null).expectStatus().isOk();
    }

    // ------------------------------------------------------------------ campus

    @Test
    void unCoursDeCampusEstInvisibleDepuisUneAutreInstitutionEtValideParSonAdministrateur() {
        String coursId = client.post().uri("/api/catalogue/cours")
                .headers(h -> h.setBearerAuth(jeton("formateur-a")))
                .header("X-Institution-Id", institutionA.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("titre", "Algèbre", "diffusion", "PRIVE_CAMPUS"))
                .exchange().expectStatus().isCreated()
                .expectBody(Map.class).returnResult().getResponseBody().get("id").toString();

        client.get().uri("/api/catalogue/cours/{id}", coursId)
                .headers(h -> h.setBearerAuth(jeton("admin-b")))
                .header("X-Institution-Id", institutionB.toString())
                .exchange().expectStatus().isNotFound();
        client.get().uri("/api/catalogue/campus/cours")
                .headers(h -> h.setBearerAuth(jeton("admin-a")))
                .header("X-Institution-Id", institutionA.toString())
                .exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.elements[?(@.id == '" + coursId + "')]").exists();
        client.get().uri("/api/catalogue/campus/cours")
                .headers(h -> h.setBearerAuth(jeton("admin-b")))
                .header("X-Institution-Id", institutionB.toString())
                .exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.elements[?(@.id == '" + coursId + "')]").doesNotExist();

        // les autres modules lisent l'institution d'un cours publié
        base.sql("UPDATE catalogue_cours_version SET etat = 'PUBLIE', publiee_le = now() WHERE cours_id = :c")
                .bind("c", UUID.fromString(coursId)).then().block();
        assertThat(etats.etatDuCours(UUID.fromString(coursId)).block())
                .isEqualTo(new EtatCours(UUID.fromString(coursId), institutionA, Etat.PUBLIE, 1));
    }

    // ------------------------------------------------------------------ contraintes du schéma

    @Test
    void laBaseRefuseDeuxVersionsDeTravailEtUnCoursDeCampusSansInstitution() {
        String coursId = creerCours(vendeur, "Cours " + UUID.randomUUID(), "PUBLIC_GRATUIT");

        // une seconde version BROUILLON pour le même cours : index unique partiel
        assertThatThrownBy(() -> base.sql("INSERT INTO catalogue_cours_version (id, cours_id, numero, etat, titre, "
                        + "description, langue, cree_le) VALUES (:id, :cours, 2, 'BROUILLON', 't', '', 'fr', now())")
                .bind("id", UUID.randomUUID()).bind("cours", UUID.fromString(coursId)).then().block())
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ux_catalogue_version_ouverte");
        // un cours PRIVE_CAMPUS sans institution
        assertThatThrownBy(() -> base.sql("INSERT INTO catalogue_cours (id, auteur_id, diffusion, cree_le) "
                        + "VALUES (:id, 'x', 'PRIVE_CAMPUS', now())")
                .bind("id", UUID.randomUUID()).then().block())
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_catalogue_cours_institution");
    }

    // ------------------------------------------------------------------ aides

    @Test
    void uneUniteAcheteeSeLitAvecLeDroitDuModuleAcces() {
        String coursId = creerCours(vendeur, "Lecture " + UUID.randomUUID(), "PUBLIC_PAYANT");
        String[] su = sectionEtVideo(vendeur, coursId);
        put(vendeur, "/api/catalogue/cours/" + coursId + "/unites/" + su[1], Map.of("titre", "Introduction",
                "type", "VIDEO", "obligatoire", true, "apercu", false, "nombreElements", 12)).expectStatus().isOk();
        put(vendeur, "/api/catalogue/cours/" + coursId + "/unites/" + su[1] + "/contenu",
                Map.of("fichierId", rattacherFichierPublic(vendeur))).expectStatus().isOk();
        String chemin = "/api/catalogue/lecture/unites/" + su[1];

        // jamais publiée : inconnue de tous, même de M8
        lire("acheteur-l", chemin).expectStatus().isNotFound();

        // prévisualisation sans publication (TE-08-13) : lien partageable, lu sans compte
        Map<?, ?> lien = post(vendeur, "/api/catalogue/cours/" + coursId + "/previsualisations", null)
                .expectStatus().isCreated().expectBody(Map.class).returnResult().getResponseBody();
        String jeton = lien.get("jeton").toString();
        client.get().uri("/api/public/catalogue/previsualisations/{j}", jeton).exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.cours.version.etat").isEqualTo("BROUILLON")
                .jsonPath("$.cours.version.sections[0].unites[0].contenu.lienLecture")
                .value(l -> assertThat((String) l).startsWith("https://files.test/"));
        client.get().uri("/api/public/catalogue/previsualisations/{j}", "inconnu").exchange().expectStatus().isNotFound();
        post("acheteur-l", "/api/catalogue/cours/" + coursId + "/previsualisations", null).expectStatus().isNotFound();
        // l'équipe liste ses liens (sans jeton) et en révoque un : il répond alors 404
        lire(vendeur, "/api/catalogue/cours/" + coursId + "/previsualisations").expectStatus().isOk()
                .expectBody().jsonPath("$[0].id").isEqualTo(lien.get("id")).jsonPath("$[0].jeton").doesNotExist();
        post(vendeur, "/api/catalogue/cours/" + coursId + "/previsualisations/" + lien.get("id") + "/revocation", null)
                .expectStatus().isNoContent();
        client.get().uri("/api/public/catalogue/previsualisations/{j}", jeton).exchange().expectStatus().isNotFound();
        post(vendeur, "/api/catalogue/cours/" + coursId + "/previsualisations/" + lien.get("id") + "/revocation", null)
                .expectStatus().isNotFound();

        post(vendeur, "/api/catalogue/cours/" + coursId + "/soumission", null).expectStatus().isOk();
        post("admin-p", "/api/catalogue/moderation/cours/" + coursId + "/publication", null).expectStatus().isOk();

        // l'auteur lit son propre cours ; un visiteur sans droit reçoit le motif de M8
        lire(vendeur, chemin).expectStatus().isOk().expectBody()
                .jsonPath("$.version").isEqualTo(1)
                .jsonPath("$.lienLecture").value(l -> assertThat((String) l).startsWith("https://files.test/"));
        lire("acheteur-l", chemin).expectStatus().isForbidden()
                .expectBody().jsonPath("$.code").isEqualTo("AUCUN_DROIT_ACTIF");

        // droit d'achat créé par M8 (comme après un paiement confirmé) : la lecture est ouverte
        droits.accorder(new AccorderDroitUseCase.AccorderDroitCommande("acheteur-l", TypeCible.UNITE, su[1], null,
                OrigineDroit.ACHAT, "paiement-" + UUID.randomUUID(), null, null)).block();
        lire("acheteur-l", chemin).expectStatus().isOk().expectBody()
                .jsonPath("$.uniteId").isEqualTo(su[1])
                .jsonPath("$.titre").isEqualTo("Introduction")
                .jsonPath("$.lienLecture").value(l -> assertThat((String) l).startsWith("https://files.test/"));

        // branchement réel M6 → M8 (ProgressionAcces) : l'unité obligatoire est terminée une fois ses
        // 12 éléments consommés chez M8 ; un inconnu n'a rien terminé, et une version sans unité ne donne rien
        java.util.Set<UUID> obligatoires = java.util.Set.of(UUID.fromString(su[1]));
        UUID cours = UUID.fromString(coursId);
        assertThat(progressionM8.aTermine("acheteur-l", cours, obligatoires, obligatoires).block()).isFalse();
        // sans unité obligatoire : le droit actif suffit à l'attestation de suivi
        assertThat(progressionM8.aTermine("acheteur-l", cours, java.util.Set.of(), obligatoires).block()).isTrue();
        client.post().uri("/api/acces/unites/" + su[1] + "/progression/elements")
                .headers(h -> h.setBearerAuth(jeton("acheteur-l")))
                .bodyValue(Map.of("elements", java.util.stream.IntStream.rangeClosed(1, 12).boxed().toList()))
                .exchange().expectStatus().isOk();
        assertThat(progressionM8.aTermine("acheteur-l", cours, obligatoires, obligatoires).block()).isTrue();
        assertThat(progressionM8.aTermine("identifiant-invente", cours, obligatoires, obligatoires).block()).isFalse();
        assertThat(progressionM8.aTermine("identifiant-invente", cours, java.util.Set.of(), obligatoires).block())
                .isFalse();
        assertThat(progressionM8.aTermine("acheteur-l", cours, java.util.Set.of(), java.util.Set.of()).block())
                .isFalse();

        // retrait du cours : le détenteur garde sa lecture
        post("admin-p", "/api/catalogue/moderation/cours/" + coursId + "/retrait", Map.of("motif", "Signalement"))
                .expectStatus().isOk();
        lire("acheteur-l", chemin).expectStatus().isOk();
        lire("acheteur-l", "/api/catalogue/lecture/unites/" + UUID.randomUUID()).expectStatus().isNotFound();

        // disponibilité publique de l'unité (TE-09-11) et filtres de badges (TE-09-07)
        client.get().uri("/api/public/catalogue/cours/{c}/unites/{u}/disponibilite", coursId, su[1]).exchange()
                .expectStatus().isOk().expectBody().jsonPath("$.statut").isEqualTo("RETIREE");
        client.get().uri(u -> u.path("/api/public/catalogue/cours").queryParam("certifiante", true)
                        .queryParam("institution", UUID.randomUUID()).build())
                .exchange().expectStatus().isOk().expectBody().jsonPath("$.total").isEqualTo(0);
    }

    @Test
    void unCoFormateurEditeLeCoursEtLitSesUnitesGraceAuDroitDeM8() {
        String coursId = creerCours(vendeur, "Co-formation " + UUID.randomUUID(), "PUBLIC_PAYANT");
        String[] su = sectionEtVideo(vendeur, coursId);
        put(vendeur, "/api/catalogue/cours/" + coursId + "/unites/" + su[1], Map.of("titre", "Introduction",
                "type", "VIDEO", "obligatoire", true, "apercu", false, "nombreElements", 12)).expectStatus().isOk();
        put(vendeur, "/api/catalogue/cours/" + coursId + "/unites/" + su[1] + "/contenu",
                Map.of("fichierId", rattacherFichierPublic(vendeur))).expectStatus().isOk();
        post(vendeur, "/api/catalogue/cours/" + coursId + "/soumission", null).expectStatus().isOk();
        post("admin-p", "/api/catalogue/moderation/cours/" + coursId + "/publication", null).expectStatus().isOk();
        String lecture = "/api/catalogue/lecture/unites/" + su[1];
        String co = "co-" + UUID.randomUUID();

        lire(co, lecture).expectStatus().isForbidden();
        post(vendeur, "/api/catalogue/cours/" + coursId + "/co-formateurs", Map.of("utilisateurId", co))
                .expectStatus().isCreated().expectBody().jsonPath("$.coFormateurId").isEqualTo(co);
        post(vendeur, "/api/catalogue/cours/" + coursId + "/co-formateurs", Map.of("utilisateurId", co))
                .expectStatus().isEqualTo(409).expectBody().jsonPath("$.code").isEqualTo("CO_FORMATEUR_DEJA_ATTRIBUE");
        relais.relayer().block();

        // droit CO_FORMATEUR créé par M8 : lecture ouverte ; édition et nouvelle version, pas de soumission
        lire(co, lecture).expectStatus().isOk();
        lire(co, "/api/catalogue/cours/" + coursId + "/permissions").expectStatus().isOk()
                .expectBody().jsonPath("$.role").isEqualTo("CO_FORMATEUR");
        post(co, "/api/catalogue/cours/" + coursId + "/versions", null).expectStatus().isCreated();
        post(co, "/api/catalogue/cours/" + coursId + "/sections", Map.of("titre", "Exercices")).expectStatus().isCreated();
        // note de version de l'unité dans la v2 (TE-08-11)
        put(co, "/api/catalogue/cours/" + coursId + "/unites/" + su[1] + "/note-de-version",
                Map.of("note", "Sous-titres ajoutés")).expectStatus().isOk()
                .expectBody().jsonPath("$.version").isEqualTo(2).jsonPath("$.notePar").isEqualTo(co);
        lire(vendeur, "/api/catalogue/cours/" + coursId + "/unites/" + su[1] + "/historique").expectStatus().isOk()
                .expectBody().jsonPath("$.length()").isEqualTo(2)
                .jsonPath("$[1].note").isEqualTo("Sous-titres ajoutés");
        post(co, "/api/catalogue/cours/" + coursId + "/soumission", null).expectStatus().isForbidden()
                .expectBody().jsonPath("$.code").isEqualTo("CO_FORMATEUR_LIMITE");
        lire(co, "/api/catalogue/co-formateur/cours").expectStatus().isOk()
                .expectBody().jsonPath("$[0].coursId").isEqualTo(coursId);

        // retrait : plus d'édition, droit révoqué par M8
        post(vendeur, "/api/catalogue/cours/" + coursId + "/co-formateurs/" + co + "/retrait",
                Map.of("motif", "Fin de mission")).expectStatus().isOk();
        relais.relayer().block();
        post(co, "/api/catalogue/cours/" + coursId + "/sections", Map.of("titre", "Trop tard")).expectStatus().isNotFound();
        lire(co, lecture).expectStatus().isForbidden();
    }

    private WebTestClient.ResponseSpec lire(String utilisateur, String chemin) {
        return client.get().uri(chemin).headers(h -> h.setBearerAuth(jeton(utilisateur))).exchange();
    }

    private String creerCoursCompletAvecApercu(String auteur, String titre) {
        return creerCoursCompletAvecApercu(auteur, titre, "Informatique", "DEBUTANT");
    }

    private String creerCoursCompletAvecApercu(String auteur, String titre, String categorie, String niveau) {
        String coursId = creerCours(auteur, titre, "PUBLIC_PAYANT", categorie, niveau);
        String[] su = sectionEtVideo(auteur, coursId);
        String fichier = rattacherFichierPublic(auteur);
        put(auteur, "/api/catalogue/cours/" + coursId + "/unites/" + su[1] + "/contenu", Map.of("fichierId", fichier))
                .expectStatus().isOk();
        return coursId;
    }

    private String creerCours(String auteur, String titre, String diffusion) {
        return creerCours(auteur, titre, diffusion, "Informatique", "DEBUTANT");
    }

    private String creerCours(String auteur, String titre, String diffusion, String categorie, String niveau) {
        return post(auteur, "/api/catalogue/cours", Map.of("titre", titre, "description",
                "Adressage et routage", "langue", "fr", "diffusion", diffusion, "categorie", categorie,
                "niveau", niveau))
                .expectStatus().isCreated()
                .expectBody(Map.class).returnResult().getResponseBody().get("id").toString();
    }

    /** Ajoute une section et une unité vidéo en aperçu ; renvoie {sectionId, uniteId}. */
    @SuppressWarnings("unchecked")
    private String[] sectionEtVideo(String auteur, String coursId) {
        Map<String, Object> apresSection = post(auteur, "/api/catalogue/cours/" + coursId + "/sections",
                Map.of("titre", "Bases")).expectStatus().isCreated()
                .expectBody(Map.class).returnResult().getResponseBody();
        Map<String, Object> section = (Map<String, Object>) ((List<?>) ((Map<String, Object>) apresSection
                .get("version")).get("sections")).get(0);
        String sectionId = section.get("id").toString();
        Map<String, Object> apresUnite = post(auteur, "/api/catalogue/cours/" + coursId + "/sections/" + sectionId
                + "/unites", Map.of("titre", "Introduction", "type", "VIDEO", "apercu", true, "nombreElements", 12))
                .expectStatus().isCreated().expectBody(Map.class).returnResult().getResponseBody();
        Map<String, Object> unite = (Map<String, Object>) ((List<?>) ((Map<String, Object>) ((List<?>) ((Map<String,
                Object>) apresUnite.get("version")).get("sections")).get(0)).get("unites")).get(0);
        return new String[] {sectionId, unite.get("id").toString()};
    }

    /** Rattache chez M9 un fichier public de contenu appartenant à {@code proprietaire} ; renvoie son UUID M9. */
    private String rattacherFichierPublic(String proprietaire) {
        return post(proprietaire, "/api/plateforme/fichiers-publics", Map.of("kernelFileId", "kf-" + UUID.randomUUID(),
                "usage", "CONTENU", "nom", "intro.mp4", "typeMime", "video/mp4", "tailleOctets", 2048))
                .expectStatus().isCreated()
                .expectBody(Map.class).returnResult().getResponseBody().get("id").toString();
    }

    private String evenement(String cle) {
        return base.sql("SELECT type FROM socle_evenement_sortant WHERE cle_idempotence = :c").bind("c", cle)
                .map((row, meta) -> row.get("type", String.class)).one().block();
    }

    private WebTestClient.ResponseSpec post(String utilisateur, String chemin, Object corps) {
        WebTestClient.RequestBodySpec requete = client.post().uri(chemin)
                .headers(h -> h.setBearerAuth(jeton(utilisateur)));
        return corps == null ? requete.exchange()
                : requete.contentType(MediaType.APPLICATION_JSON).bodyValue(corps).exchange();
    }

    private WebTestClient.ResponseSpec put(String utilisateur, String chemin, Object corps) {
        return client.put().uri(chemin).headers(h -> h.setBearerAuth(jeton(utilisateur)))
                .contentType(MediaType.APPLICATION_JSON).bodyValue(corps).exchange();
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
            return new RSAKeyGenerator(2048).keyID("cle-de-test-catalogue").generate();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }
}
