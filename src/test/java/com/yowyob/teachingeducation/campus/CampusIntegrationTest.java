package com.yowyob.teachingeducation.campus;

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

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "yowyob.kernel.tenant-id=" + CampusIntegrationTest.TENANT,
    "teaching.securite.verifier-tenant=true"
})
class CampusIntegrationTest {

    static final String TENANT = "tenant-campus-test";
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

    @Test
    void fluxCompletProgrammeClasseRessourceEtIsolation() {
        // 1. Création d'un programme par admin-a dans institution A
        String progA = client.post().uri("/api/campus/programmes")
                .headers(h -> h.setBearerAuth(jeton("admin-a")))
                .header("X-Institution-Id", institutionA.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("intitule", "Master Génie Logiciel", "annee", "2026-2027"))
                .exchange()
                .expectStatus().isCreated()
                .expectBody(Map.class).returnResult().getResponseBody().get("id").toString();

        // 2. Un étudiant ne peut pas créer de programme (403)
        client.post().uri("/api/campus/programmes")
                .headers(h -> h.setBearerAuth(jeton("etudiant-a")))
                .header("X-Institution-Id", institutionA.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("intitule", "Programme interdit", "annee", "2026-2027"))
                .exchange()
                .expectStatus().isForbidden();

        // 3. Isolation : le programme de A est introuvable (404) depuis institution B
        client.get().uri("/api/campus/programmes/{id}", progA)
                .headers(h -> h.setBearerAuth(jeton("admin-b")))
                .header("X-Institution-Id", institutionB.toString())
                .exchange()
                .expectStatus().isNotFound();

        // 4. Création d'une classe virtuelle et d'une ressource dans institution A
        String classeA = client.post().uri("/api/campus/classes")
                .headers(h -> h.setBearerAuth(jeton("formateur-a")))
                .header("X-Institution-Id", institutionA.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("nom", "M1 GL - Architecture", "anneeAcademique", "2026-2027", "programmeId", progA))
                .exchange()
                .expectStatus().isCreated()
                .expectBody(Map.class).returnResult().getResponseBody().get("id").toString();

        client.post().uri("/api/campus/classes/{classeId}/ressources", classeA)
                .headers(h -> h.setBearerAuth(jeton("formateur-a")))
                .header("X-Institution-Id", institutionA.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("titre", "Support Cours 1", "type", "COURS"))
                .exchange()
                .expectStatus().isCreated();

        // 5. Isolation : la classe de A est invisible (404) depuis institution B
        client.get().uri("/api/campus/classes/{id}", classeA)
                .headers(h -> h.setBearerAuth(jeton("admin-b")))
                .header("X-Institution-Id", institutionB.toString())
                .exchange()
                .expectStatus().isNotFound();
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
                    .claim("email", utilisateur + "@campus.test")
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
            return new RSAKeyGenerator(2048).keyID("cle-campus-test").generate();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }
}
