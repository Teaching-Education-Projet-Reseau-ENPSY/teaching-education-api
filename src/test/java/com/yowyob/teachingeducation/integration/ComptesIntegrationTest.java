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
import com.yowyob.teachingeducation.comptes.application.port.in.TraiterExportsUseCase;
import com.yowyob.teachingeducation.comptes.application.port.in.TraiterSuppressionsUseCase;
import com.yowyob.teachingeducation.comptes.application.port.out.ExportRepositoryPort;
import com.yowyob.teachingeducation.comptes.application.port.out.SuppressionRepositoryPort;
import com.yowyob.teachingeducation.comptes.application.port.out.VersementsEnCoursPort;
import com.yowyob.teachingeducation.comptes.domain.ExportDonnees;
import com.yowyob.teachingeducation.kernel.KernelClientProperties;
import com.yowyob.teachingeducation.shared.autorisation.application.port.in.GererAutorisationsUseCase;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.securite.SecuriteConfiguration;
import com.yowyob.teachingeducation.shared.securite.SecuriteProperties;
import com.yowyob.teachingeducation.shared.web.ApiExceptionHandler;
import com.yowyob.teachingeducation.shared.web.ErreurApi;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.reactive.function.client.WebClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Module comptes sur une vraie base (contrat docs/contrats/comptes.yaml) : GET /api/comptes/moi et
 * consentements, refus des comptes campus, unicité d'un consentement par version, suppression du
 * compte et export des données.
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "yowyob.kernel.tenant-id=" + ComptesIntegrationTest.TENANT,
    "teaching.securite.verifier-tenant=true",
    "teaching.comptes.politique.version=2026-12",
    "teaching.comptes.politique.en-vigueur-depuis=2026-12-01",
    "teaching.evenements.relais-actif=false",
    "spring.task.scheduling.enabled=false"
})
class ComptesIntegrationTest {

    static final String TENANT = "tenant-teaching-test";
    static final RSAKey CLE = genererCle();
    /** Vendeurs dont M8 signalerait un versement en cours. */
    static final Set<String> VENDEURS_EN_VERSEMENT = ConcurrentHashMap.newKeySet();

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

        @Bean
        @Primary
        VersementsEnCoursPort versementsDeTest() {
            return vendeur -> Mono.just(VENDEURS_EN_VERSEMENT.contains(vendeur));
        }
    }

    @Value("${local.server.port}")
    int port;

    @Autowired
    GererAutorisationsUseCase autorisations;

    @Autowired
    DatabaseClient base;

    @Autowired
    ApiExceptionHandler gestionnaire;

    @Autowired
    TraiterSuppressionsUseCase traitements;

    @Autowired
    SuppressionRepositoryPort depotSuppressions;

    @Autowired
    ExportRepositoryPort depotExports;

    @Autowired
    TraiterExportsUseCase traitementsExports;

    WebTestClient client;
    String moi;

    @BeforeEach
    void preparer() {
        client = WebTestClient.bindToServer().baseUrl("http://localhost:" + port)
                .responseTimeout(Duration.ofSeconds(20)).build();
        moi = "public-" + UUID.randomUUID();
    }

    private WebTestClient.ResponseSpec consentir(String utilisateur, Object corps) {
        return client.post().uri("/api/comptes/moi/consentements")
                .headers(h -> h.setBearerAuth(jeton(utilisateur)))
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(corps)
                .exchange();
    }

    private static Map<String, String> politique(String version) {
        return Map.of("document", "POLITIQUE_CONFIDENTIALITE", "version", version);
    }

    @Test
    void unNouveauComptePublicDoitConsentir() {
        client.get().uri("/api/comptes/moi").headers(h -> h.setBearerAuth(jeton(moi)))
                .exchange().expectStatus().isOk()
                .expectBody()
                .jsonPath("$.id").isEqualTo(moi)
                .jsonPath("$.email").isEqualTo(moi + "@exemple.test")
                .jsonPath("$.consentementRequis").isEqualTo(true)
                .jsonPath("$.politiqueEnVigueur.version").isEqualTo("2026-12")
                .jsonPath("$.politiqueEnVigueur.enVigueurDepuis").isEqualTo("2026-12-01");
    }

    @Test
    void consentirCree201PuisRend200SansDoublon() {
        Map<?, ?> cree = consentir(moi, politique("2026-12")).expectStatus().isCreated()
                .expectBody(Map.class).returnResult().getResponseBody();
        String id = cree.get("id").toString();
        // Même date dans la 201 et la 200 : elle est tronquée à la microseconde, comme en base.
        consentir(moi, politique("2026-12")).expectStatus().isOk()
                .expectBody().jsonPath("$.id").isEqualTo(id)
                .jsonPath("$.accepteLe").isEqualTo(cree.get("accepteLe"));

        client.get().uri("/api/comptes/moi").headers(h -> h.setBearerAuth(jeton(moi)))
                .exchange().expectStatus().isOk()
                .expectBody()
                .jsonPath("$.consentementRequis").isEqualTo(false)
                .jsonPath("$.dernierConsentement.id").isEqualTo(id)
                .jsonPath("$.dernierConsentement.document").isEqualTo("POLITIQUE_CONFIDENTIALITE");
        client.get().uri("/api/comptes/moi/consentements").headers(h -> h.setBearerAuth(jeton(moi)))
                .exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.total").isEqualTo(1).jsonPath("$.elements[0].id").isEqualTo(id);
    }

    @Test
    void desConsentementsSimultanesNeCreentQuUneLigne() {
        WebClient web = WebClient.create("http://localhost:" + port);
        String j = jeton(moi);
        List<Integer> statuts = Flux.range(0, 8)
                .flatMap(i -> web.post().uri("/api/comptes/moi/consentements")
                        .headers(h -> h.setBearerAuth(j))
                        .contentType(MediaType.APPLICATION_JSON)
                        .bodyValue(politique("2026-12"))
                        .exchangeToMono(r -> r.releaseBody().thenReturn(r.statusCode().value())), 8)
                .collectList().block(Duration.ofSeconds(30));

        assertThat(statuts).hasSize(8).allMatch(s -> s == 200 || s == 201);
        assertThat(statuts).filteredOn(s -> s == 201).hasSize(1);
        Long lignes = base.sql("SELECT count(*) AS n FROM comptes_consentement WHERE utilisateur_id = :u")
                .bind("u", moi).map(l -> l.get("n", Long.class)).one().block();
        assertThat(lignes).isEqualTo(1);
    }

    @Test
    void uneVersionPerimeeEstRefusee409() {
        consentir(moi, politique("2026-06")).expectStatus().isEqualTo(HttpStatus.CONFLICT)
                .expectBody().jsonPath("$.code").isEqualTo("POLITIQUE_PERIMEE");
    }

    @Test
    void unCorpsInvalideEstRefuse400() {
        consentir(moi, Map.of("version", "2026-12")).expectStatus().isBadRequest()
                .expectBody().jsonPath("$.details.document").exists();
        consentir(moi, Map.of("document", "CGU", "version", "2026-12")).expectStatus().isBadRequest();
    }

    @Test
    void unCompteCampusRecoit403CompteCampus() {
        String etudiant = "etudiant-" + UUID.randomUUID();
        autorisations.attribuer(UUID.randomUUID(), etudiant, RoleCampus.ETUDIANT).block();

        client.get().uri("/api/comptes/moi").headers(h -> h.setBearerAuth(jeton(etudiant)))
                .exchange().expectStatus().isForbidden()
                .expectBody().jsonPath("$.code").isEqualTo("COMPTE_CAMPUS");
        consentir(etudiant, politique("2026-12")).expectStatus().isForbidden()
                .expectBody().jsonPath("$.code").isEqualTo("COMPTE_CAMPUS");
    }

    @Test
    void sansJeton401() {
        client.get().uri("/api/comptes/moi").exchange().expectStatus().isUnauthorized();
    }

    @Test
    void laContrainteDUniciteDeclareeDonneSonCode() {
        String sql = "INSERT INTO comptes_consentement (id, utilisateur_id, document, version, accepte_le) "
                + "VALUES (:id, :u, 'POLITIQUE_CONFIDENTIALITE', '2026-12', now())";
        base.sql(sql).bind("id", UUID.randomUUID()).bind("u", moi).then().block();
        Throwable erreur = base.sql(sql).bind("id", UUID.randomUUID()).bind("u", moi).then()
                .then(Mono.<Throwable>empty()).onErrorResume(Mono::just).block();

        ErreurApi reponse = gestionnaire.doublon((DuplicateKeyException) erreur, null).block().getBody();

        assertThat(reponse.status()).isEqualTo(409);
        assertThat(reponse.code()).isEqualTo("CONSENTEMENT_DEJA_ENREGISTRE");
    }

    private WebTestClient.ResponseSpec supprimer(String utilisateur, Object corps) {
        return client.post().uri("/api/comptes/moi/suppression")
                .headers(h -> h.setBearerAuth(jeton(utilisateur)))
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(corps)
                .exchange();
    }

    private Long evenementsSuppression(String utilisateur) {
        return base.sql("SELECT count(*) AS n FROM socle_evenement_sortant WHERE cle_idempotence = :c")
                .bind("c", "compte-supprime:" + utilisateur)
                .map(l -> l.get("n", Long.class)).one().block();
    }

    @Test
    void laSuppressionEffectueePublieLEvenementPuisRefuseLeJeton() {
        supprimer(moi, Map.of("confirmation", "SUPPRIMER")).expectStatus().isOk()
                .expectBody()
                .jsonPath("$.etat").isEqualTo("EFFECTUEE")
                .jsonPath("$.effectueeLe").exists();
        assertThat(evenementsSuppression(moi)).isEqualTo(1);

        client.get().uri("/api/comptes/moi").headers(h -> h.setBearerAuth(jeton(moi)))
                .exchange().expectStatus().isForbidden()
                .expectBody().jsonPath("$.code").isEqualTo("COMPTE_SUPPRIME");
        supprimer(moi, Map.of("confirmation", "SUPPRIMER")).expectStatus().isForbidden();
        assertThat(evenementsSuppression(moi)).isEqualTo(1);
    }

    @Test
    void desSuppressionsSimultaneesNePublientQuUnEvenement() {
        WebClient web = WebClient.create("http://localhost:" + port);
        String j = jeton(moi);
        List<Integer> statuts = Flux.range(0, 6)
                .flatMap(i -> web.post().uri("/api/comptes/moi/suppression")
                        .headers(h -> h.setBearerAuth(j))
                        .contentType(MediaType.APPLICATION_JSON)
                        .bodyValue(Map.of("confirmation", "SUPPRIMER"))
                        .exchangeToMono(r -> r.releaseBody().thenReturn(r.statusCode().value())), 6)
                .collectList().block(Duration.ofSeconds(30));

        assertThat(statuts).hasSize(6).allMatch(s -> s == 200 || s == 403);
        assertThat(evenementsSuppression(moi)).isEqualTo(1);
    }

    @Test
    void uneConfirmationIncorrecteEstRefusee400() {
        supprimer(moi, Map.of("confirmation", "oui")).expectStatus().isBadRequest()
                .expectBody().jsonPath("$.code").isEqualTo("CONFIRMATION_INVALIDE");
        client.get().uri("/api/comptes/moi/suppression").headers(h -> h.setBearerAuth(jeton(moi)))
                .exchange().expectStatus().isNotFound();
    }

    private boolean aTransmettreAuKernel(String utilisateur) {
        return Boolean.TRUE.equals(depotSuppressions.aTransmettreAuKernel(10_000)
                .any(utilisateur::equals).block(Duration.ofSeconds(10)));
    }

    @Test
    void laSuppressionEffectueeEstConsigneePourLeKernelJusquASaTransmission() {
        String differe = "public-" + UUID.randomUUID();
        VENDEURS_EN_VERSEMENT.add(differe);
        try {
            supprimer(differe, Map.of("confirmation", "SUPPRIMER")).expectStatus().isAccepted();
            assertThat(aTransmettreAuKernel(differe)).isFalse(); // différée : rien à transmettre encore
        } finally {
            VENDEURS_EN_VERSEMENT.remove(differe);
        }

        supprimer(moi, Map.of("confirmation", "SUPPRIMER")).expectStatus().isOk();
        assertThat(aTransmettreAuKernel(moi)).isTrue();

        Instant transmise = Instant.now().truncatedTo(ChronoUnit.MICROS);
        assertThat(depotSuppressions.marquerTransmiseAuKernel(moi, transmise).block()).isTrue();
        assertThat(depotSuppressions.marquerTransmiseAuKernel(moi, transmise).block()).isFalse(); // déjà transmise
        assertThat(aTransmettreAuKernel(moi)).isFalse();
        assertThat(depotSuppressions.trouver(moi).block().transmiseKernelLe()).isEqualTo(transmise);
    }

    @Test
    void unVersementEnCoursDiffereLaSuppressionJusquASaCloture() {
        VENDEURS_EN_VERSEMENT.add(moi);

        supprimer(moi, Map.of("confirmation", "SUPPRIMER")).expectStatus().isAccepted()
                .expectBody()
                .jsonPath("$.etat").isEqualTo("DIFFEREE")
                .jsonPath("$.motif").isEqualTo("VERSEMENT_EN_COURS");
        supprimer(moi, Map.of("confirmation", "SUPPRIMER")).expectStatus().isAccepted();
        client.get().uri("/api/comptes/moi").headers(h -> h.setBearerAuth(jeton(moi)))
                .exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.suppression.etat").isEqualTo("DIFFEREE");
        traitements.reprendreDifferees().block();
        assertThat(evenementsSuppression(moi)).isZero();

        VENDEURS_EN_VERSEMENT.remove(moi);
        traitements.reprendreDifferees().block();

        assertThat(evenementsSuppression(moi)).isEqualTo(1);
        client.get().uri("/api/comptes/moi").headers(h -> h.setBearerAuth(jeton(moi)))
                .exchange().expectStatus().isForbidden()
                .expectBody().jsonPath("$.code").isEqualTo("COMPTE_SUPPRIME");
    }

    // ----- Export des données (CU02, étapes 3-4) -----

    private WebTestClient.ResponseSpec demanderExport(String utilisateur) {
        return client.post().uri("/api/comptes/moi/exports").headers(h -> h.setBearerAuth(jeton(utilisateur)))
                .exchange();
    }

    /** La production est en tâche de fond : on attend que l'export quitte EN_PREPARATION. */
    private Map<?, ?> attendreExport(String utilisateur, String exportId) {
        Instant limite = Instant.now().plusSeconds(15);
        while (true) {
            Map<?, ?> export = client.get().uri("/api/comptes/moi/exports/" + exportId)
                    .headers(h -> h.setBearerAuth(jeton(utilisateur)))
                    .exchange().expectStatus().isOk().expectBody(Map.class).returnResult().getResponseBody();
            if (!"EN_PREPARATION".equals(export.get("etat")) || Instant.now().isAfter(limite)) {
                return export;
            }
            try {
                Thread.sleep(100);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(e);
            }
        }
    }

    private String exportPret(String utilisateur) {
        Map<?, ?> demande = demanderExport(utilisateur).expectStatus().isAccepted()
                .expectBody(Map.class).returnResult().getResponseBody();
        assertThat(demande.get("etat")).isEqualTo("EN_PREPARATION");
        String id = demande.get("id").toString();
        assertThat(attendreExport(utilisateur, id).get("etat")).isEqualTo("PRET");
        return id;
    }

    private String lien(String utilisateur, String exportId) {
        return client.get().uri("/api/comptes/moi/exports/" + exportId + "/lien")
                .headers(h -> h.setBearerAuth(jeton(utilisateur)))
                .exchange().expectStatus().isOk().expectBody(Map.class).returnResult().getResponseBody()
                .get("url").toString();
    }

    private static Map<String, String> fichiersDe(byte[] zip) throws IOException {
        Map<String, String> fichiers = new java.util.LinkedHashMap<>();
        try (ZipInputStream entree = new ZipInputStream(new ByteArrayInputStream(zip), StandardCharsets.UTF_8)) {
            for (ZipEntry e = entree.getNextEntry(); e != null; e = entree.getNextEntry()) {
                fichiers.put(e.getName(), new String(entree.readAllBytes(), StandardCharsets.UTF_8));
            }
        }
        return fichiers;
    }

    @Test
    void lExportEstProduitPuisTelechargeParUnLienSigneSansJeton() throws IOException {
        consentir(moi, politique("2026-12")).expectStatus().isCreated();
        String id = exportPret(moi);

        String url = lien(moi, id);
        assertThat(url).startsWith("http://localhost:" + port + "/api/public/comptes/exports/" + id + "/archive?");
        byte[] zip = client.get().uri(java.net.URI.create(url)).exchange()
                .expectStatus().isOk()
                .expectHeader().contentType("application/zip")
                .expectHeader().valueMatches("Content-Disposition", "attachment;.*mes-donnees-teaching-education\\.zip.*")
                .expectHeader().valueEquals("Cache-Control", "no-store")
                .expectBody(byte[].class).returnResult().getResponseBody();

        Map<String, String> fichiers = fichiersDe(zip);
        assertThat(fichiers).containsKeys("LISEZMOI.txt", "compte.json", "consentements.json");
        assertThat(fichiers.get("compte.json")).contains(moi + "@exemple.test");
        assertThat(fichiers.get("consentements.json")).contains("2026-12");
        client.get().uri("/api/comptes/moi/exports").headers(h -> h.setBearerAuth(jeton(moi)))
                .exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.total").isEqualTo(1)
                .jsonPath("$.elements[0].id").isEqualTo(id)
                .jsonPath("$.elements[0].tailleOctets").isEqualTo(zip.length);
    }

    @Test
    void unLienFalsifieOuLExportDUnAutreSontRefuses() {
        String id = exportPret(moi);
        String url = lien(moi, id);

        client.get().uri(java.net.URI.create(url.replaceAll("signature=[^&]+", "signature=faux"))).exchange()
                .expectStatus().isNotFound()
                .expectBody().jsonPath("$.code").isEqualTo("RESSOURCE_INTROUVABLE");
        client.get().uri(java.net.URI.create(url.replaceAll("expire=\\d+", "expire=9999999999"))).exchange()
                .expectStatus().isNotFound();
        String autre = "public-" + UUID.randomUUID();
        client.get().uri("/api/comptes/moi/exports/" + id + "/lien").headers(h -> h.setBearerAuth(jeton(autre)))
                .exchange().expectStatus().isNotFound();
    }

    @Test
    void uneSeuleDemandeEnPreparationParUtilisateur() {
        String u = "public-" + UUID.randomUUID();
        Instant maintenant = Instant.now().truncatedTo(ChronoUnit.MICROS);

        assertThat(depotExports.inserer(ExportDonnees.demande(u, maintenant)).block()).isTrue();
        assertThat(depotExports.inserer(ExportDonnees.demande(u, maintenant)).block()).isFalse();
        demanderExport(u).expectStatus().isEqualTo(HttpStatus.CONFLICT)
                .expectBody().jsonPath("$.code").isEqualTo("EXPORT_EN_COURS");
        assertThat(depotExports.inserer(ExportDonnees.demande("public-" + UUID.randomUUID(), maintenant)).block())
                .isTrue();
    }

    @Test
    void lesEtatsNonTelechargeablesDonnent409Et410() {
        String u = "public-" + UUID.randomUUID();
        Instant ancien = Instant.now().minus(Duration.ofDays(10)).truncatedTo(ChronoUnit.MICROS);
        ExportDonnees enCours = ExportDonnees.demande(u, Instant.now().truncatedTo(ChronoUnit.MICROS));
        depotExports.inserer(enCours).block();
        client.get().uri("/api/comptes/moi/exports/" + enCours.id() + "/lien").headers(h -> h.setBearerAuth(jeton(u)))
                .exchange().expectStatus().isEqualTo(HttpStatus.CONFLICT)
                .expectBody().jsonPath("$.code").isEqualTo("EXPORT_NON_PRET");

        // Préparation interrompue (redémarrage) : le nettoyage la met en échec.
        base.sql("UPDATE comptes_export SET demande_le = :le WHERE id = :id")
                .bind("le", ancien).bind("id", enCours.id()).then().block();
        traitementsExports.nettoyer().block();
        client.get().uri("/api/comptes/moi/exports/" + enCours.id() + "/lien").headers(h -> h.setBearerAuth(jeton(u)))
                .exchange().expectStatus().isEqualTo(HttpStatus.CONFLICT)
                .expectBody().jsonPath("$.code").isEqualTo("EXPORT_ECHEC");

        // Archive échue : présentée EXPIRE, lien 410, puis supprimée par le nettoyage.
        String id = exportPret(u);
        base.sql("UPDATE comptes_export SET disponible_jusqu_au = :le WHERE id = :id")
                .bind("le", Instant.now().minusSeconds(1)).bind("id", UUID.fromString(id)).then().block();
        client.get().uri("/api/comptes/moi/exports/" + id).headers(h -> h.setBearerAuth(jeton(u)))
                .exchange().expectStatus().isOk().expectBody().jsonPath("$.etat").isEqualTo("EXPIRE");
        client.get().uri("/api/comptes/moi/exports/" + id + "/lien").headers(h -> h.setBearerAuth(jeton(u)))
                .exchange().expectStatus().isEqualTo(HttpStatus.GONE)
                .expectBody().jsonPath("$.code").isEqualTo("EXPORT_EXPIRE");
        traitementsExports.nettoyer().block();
        assertThat(archives(u)).isZero();
    }

    @Test
    void laSuppressionDuCompteSupprimeSesArchives() {
        String id = exportPret(moi);
        String url = lien(moi, id);
        assertThat(archives(moi)).isEqualTo(1);

        supprimer(moi, Map.of("confirmation", "SUPPRIMER")).expectStatus().isOk();

        assertThat(archives(moi)).isZero();
        client.get().uri(java.net.URI.create(url)).exchange().expectStatus().isNotFound();
        demanderExport(moi).expectStatus().isForbidden()
                .expectBody().jsonPath("$.code").isEqualTo("COMPTE_SUPPRIME");
    }

    @Test
    void unCompteCampusNePeutPasExporterParCetteRoute() {
        String etudiant = "etudiant-" + UUID.randomUUID();
        autorisations.attribuer(UUID.randomUUID(), etudiant, RoleCampus.ETUDIANT).block();

        demanderExport(etudiant).expectStatus().isForbidden()
                .expectBody().jsonPath("$.code").isEqualTo("COMPTE_CAMPUS");
        client.post().uri("/api/comptes/moi/exports").exchange().expectStatus().isUnauthorized();
    }

    private Long archives(String utilisateur) {
        return base.sql("SELECT count(*) AS n FROM comptes_export_archive WHERE utilisateur_id = :u")
                .bind("u", utilisateur).map(l -> l.get("n", Long.class)).one().block();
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
            return new RSAKeyGenerator(2048).keyID("cle-de-test-comptes").generate();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }
}
