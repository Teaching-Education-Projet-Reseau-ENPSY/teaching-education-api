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
import com.yowyob.teachingeducation.shared.web.ApiExceptionHandler;
import com.yowyob.teachingeducation.shared.web.ErreurApi;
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
 * consentements, refus des comptes campus, unicité d'un consentement par version.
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
    }

    @Value("${local.server.port}")
    int port;

    @Autowired
    GererAutorisationsUseCase autorisations;

    @Autowired
    DatabaseClient base;

    @Autowired
    ApiExceptionHandler gestionnaire;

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
        String id = consentir(moi, politique("2026-12")).expectStatus().isCreated()
                .expectBody(Map.class).returnResult().getResponseBody().get("id").toString();
        consentir(moi, politique("2026-12")).expectStatus().isOk()
                .expectBody().jsonPath("$.id").isEqualTo(id);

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
