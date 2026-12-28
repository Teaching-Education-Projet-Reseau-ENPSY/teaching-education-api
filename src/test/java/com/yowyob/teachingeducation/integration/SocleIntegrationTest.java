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
import com.yowyob.teachingeducation.kernel.KernelClientProperties;
import com.yowyob.teachingeducation.shared.autorisation.application.port.in.GererAutorisationsUseCase;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.securite.SecuriteConfiguration;
import com.yowyob.teachingeducation.shared.securite.SecuriteProperties;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Le socle de bout en bout, sur une vraie base PostgreSQL : migrations Liquibase, validation des
 * jetons, format des erreurs, corrélation et, surtout, ISOLATION entre institutions (RNF-06).
 *
 * Les jetons sont signés par une clé de test qui remplace celle du Kernel ; les contrôles (émetteur,
 * expiration, tenant) sont exactement ceux de la production. Ignoré si Docker est absent.
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "yowyob.kernel.tenant-id=" + SocleIntegrationTest.TENANT,
    "teaching.securite.verifier-tenant=true",
    "spring.task.scheduling.enabled=false"
})
class SocleIntegrationTest {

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
    static class JetonsDeTest {
        @Bean
        @Primary
        ReactiveJwtDecoder decodeurDeTest(SecuriteProperties proprietes, KernelClientProperties kernel)
                throws JOSEException {
            NimbusReactiveJwtDecoder decodeur = NimbusReactiveJwtDecoder.withPublicKey(CLE.toRSAPublicKey()).build();
            decodeur.setJwtValidator(SecuriteConfiguration.validateurs(proprietes, kernel.tenantId()));
            return decodeur;
        }
    }

    @Value("${local.server.port}")
    int port;

    @Autowired
    GererAutorisationsUseCase autorisations;

    WebTestClient client;
    UUID institutionA;
    UUID institutionB;

    @BeforeEach
    void preparer() {
        client = WebTestClient.bindToServer().baseUrl("http://localhost:" + port)
                .responseTimeout(Duration.ofSeconds(20)).build();
        institutionA = UUID.randomUUID();
        institutionB = UUID.randomUUID();
        autorisations.attribuer(institutionA, "admin-a", RoleCampus.ADMINISTRATEUR).block();
        autorisations.attribuer(institutionA, "formateur-a", RoleCampus.FORMATEUR).block();
        autorisations.attribuer(institutionA, "etudiant-a", RoleCampus.ETUDIANT).block();
        autorisations.attribuer(institutionB, "admin-b", RoleCampus.ADMINISTRATEUR).block();
    }

    // ------------------------------------------------------------------ authentification

    @Test
    void lesRoutesPubliquesSontAccessiblesSansJeton() {
        client.get().uri("/actuator/health").exchange().expectStatus().isOk();
    }

    @Test
    void sansJetonLaReponseEst401AuFormatCommun() {
        client.get().uri("/api/moi").exchange()
                .expectStatus().isUnauthorized()
                .expectHeader().exists("X-Correlation-Id")
                .expectBody()
                .jsonPath("$.success").isEqualTo(false)
                .jsonPath("$.code").isEqualTo("NON_AUTHENTIFIE")
                .jsonPath("$.correlationId").exists();
    }

    @Test
    void unJetonVolumineuxDuKernelEstAccepte() {
        // Les jetons du Kernel listent toutes les permissions : plus de 8 Ko d'en-tête, la limite
        // par défaut de Netty (431 avant la correction de server.max-http-request-header-size).
        List<String> permissions = IntStream.range(0, 400).mapToObj(i -> "organization:resource-" + i + ":read").toList();
        String volumineux = jeton("formateur-a", TENANT, "kernel-core", permissions);
        assertThat(volumineux.length()).isGreaterThan(12_000);
        client.get().uri("/api/moi").headers(h -> h.setBearerAuth(volumineux))
                .exchange().expectStatus().isOk();
    }

    @Test
    void unJetonDUnAutreEspaceDeTravailEstRefuse() {
        client.get().uri("/api/moi").headers(h -> h.setBearerAuth(jeton("formateur-a", "autre-tenant", "kernel-core")))
                .exchange().expectStatus().isUnauthorized();
    }

    @Test
    void unJetonDUnAutreEmetteurEstRefuse() {
        client.get().uri("/api/moi").headers(h -> h.setBearerAuth(jeton("formateur-a", TENANT, "faux-emetteur")))
                .exchange().expectStatus().isUnauthorized();
    }

    @Test
    void moiRenvoieLesInstitutionsEtLesRoles() {
        client.get().uri("/api/moi").headers(h -> h.setBearerAuth(jeton("admin-a")))
                .header("X-Correlation-Id", "test-correlation-01")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals("X-Correlation-Id", "test-correlation-01")
                .expectBody()
                .jsonPath("$.id").isEqualTo("admin-a")
                .jsonPath("$.institutions[0].institutionId").isEqualTo(institutionA.toString())
                .jsonPath("$.institutions[0].roles[0]").isEqualTo("ADMINISTRATEUR");
    }

    // ------------------------------------------------------------------ contexte d'institution

    @Test
    void sansInstitutionLaRequeteEstInvalide() {
        client.get().uri("/api/exemple/memos").headers(h -> h.setBearerAuth(jeton("formateur-a")))
                .exchange().expectStatus().isBadRequest()
                .expectBody().jsonPath("$.code").isEqualTo("INSTITUTION_MANQUANTE");
    }

    @Test
    void unNonMembreNAccedePasALInstitution() {
        lister("admin-b", institutionA).expectStatus().isForbidden()
                .expectBody().jsonPath("$.code").isEqualTo("ACCES_REFUSE");
    }

    @Test
    void unEtudiantNePeutPasCreerDeMemo() {
        creer("etudiant-a", institutionA, "Annonce").expectStatus().isForbidden();
    }

    @Test
    void uneRequeteInvalideDetailleLesChamps() {
        creer("formateur-a", institutionA, "").expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.code").isEqualTo("REQUETE_INVALIDE")
                .jsonPath("$.details.titre").exists();
    }

    // ------------------------------------------------------------------ isolation (RNF-06)

    @Test
    void lesDonneesDUneInstitutionSontInvisiblesDepuisUneAutre() {
        String memoA = creer("formateur-a", institutionA, "Réservé à A").expectStatus().isCreated()
                .expectBody(Map.class).returnResult().getResponseBody().get("id").toString();
        creer("admin-b", institutionB, "Réservé à B").expectStatus().isCreated();

        // Chaque institution ne voit que ses mémos.
        lister("etudiant-a", institutionA).expectStatus().isOk().expectBody()
                .jsonPath("$.total").isEqualTo(1)
                .jsonPath("$.elements[0].titre").isEqualTo("Réservé à A");
        lister("admin-b", institutionB).expectStatus().isOk().expectBody()
                .jsonPath("$.total").isEqualTo(1)
                .jsonPath("$.elements[0].titre").isEqualTo("Réservé à B");

        // Le mémo de A, demandé depuis B, n'existe pas : 404, comme un identifiant inconnu.
        client.get().uri("/api/exemple/memos/{id}", memoA)
                .headers(h -> h.setBearerAuth(jeton("admin-b")))
                .header("X-Institution-Id", institutionB.toString())
                .exchange().expectStatus().isNotFound();
        client.delete().uri("/api/exemple/memos/{id}", memoA)
                .headers(h -> h.setBearerAuth(jeton("admin-b")))
                .header("X-Institution-Id", institutionB.toString())
                .exchange().expectStatus().isNotFound();

        // Il est toujours là pour A.
        client.get().uri("/api/exemple/memos/{id}", memoA)
                .headers(h -> h.setBearerAuth(jeton("etudiant-a")))
                .header("X-Institution-Id", institutionA.toString())
                .exchange().expectStatus().isOk();
    }

    @Test
    void seulLAuteurOuUnAdministrateurSupprime() {
        String memo = creer("formateur-a", institutionA, "À supprimer").expectStatus().isCreated()
                .expectBody(Map.class).returnResult().getResponseBody().get("id").toString();

        client.delete().uri("/api/exemple/memos/{id}", memo)
                .headers(h -> h.setBearerAuth(jeton("etudiant-a")))
                .header("X-Institution-Id", institutionA.toString())
                .exchange().expectStatus().isForbidden();
        client.delete().uri("/api/exemple/memos/{id}", memo)
                .headers(h -> h.setBearerAuth(jeton("admin-a")))
                .header("X-Institution-Id", institutionA.toString())
                .exchange().expectStatus().isNoContent();
        lister("admin-a", institutionA).expectBody().jsonPath("$.total").isEqualTo(0);
    }

    @Test
    void laPaginationEstAppliquee() {
        for (int i = 0; i < 3; i++) {
            creer("formateur-a", institutionA, "Mémo " + i).expectStatus().isCreated();
        }
        client.get().uri("/api/exemple/memos?page=1&taille=2")
                .headers(h -> h.setBearerAuth(jeton("formateur-a")))
                .header("X-Institution-Id", institutionA.toString())
                .exchange().expectStatus().isOk().expectBody()
                .jsonPath("$.elements.length()").isEqualTo(1)
                .jsonPath("$.total").isEqualTo(3)
                .jsonPath("$.pages").isEqualTo(2);
    }

    // ------------------------------------------------------------------ outils

    private WebTestClient.ResponseSpec creer(String utilisateur, UUID institution, String titre) {
        return client.post().uri("/api/exemple/memos")
                .headers(h -> h.setBearerAuth(jeton(utilisateur)))
                .header("X-Institution-Id", institution.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("titre", titre, "contenu", "Contenu"))
                .exchange();
    }

    private WebTestClient.ResponseSpec lister(String utilisateur, UUID institution) {
        return client.get().uri("/api/exemple/memos")
                .headers(h -> h.setBearerAuth(jeton(utilisateur)))
                .header("X-Institution-Id", institution.toString())
                .exchange();
    }

    private static String jeton(String utilisateur) {
        return jeton(utilisateur, TENANT, "kernel-core");
    }

    /** Jeton au format du Kernel Yowyob (mêmes claims). */
    private static String jeton(String utilisateur, String tenant, String emetteur) {
        return jeton(utilisateur, tenant, emetteur, List.of());
    }

    private static String jeton(String utilisateur, String tenant, String emetteur, List<String> permissions) {
        try {
            Instant maintenant = Instant.now();
            JWTClaimsSet claims = new JWTClaimsSet.Builder()
                    .issuer(emetteur)
                    .subject(utilisateur)
                    .issueTime(Date.from(maintenant))
                    .expirationTime(Date.from(maintenant.plusSeconds(600)))
                    .claim("tenantId", tenant)
                    .claim("preferredUsername", utilisateur)
                    .claim("email", utilisateur + "@exemple.test")
                    .claim("permissions", permissions)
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
            return new RSAKeyGenerator(2048).keyID("cle-de-test").generate();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }
}
