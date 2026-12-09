package com.yowyob.teachingeducation.campus;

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
        autorisations.attribuer(institutionA, "formateur-a1", RoleCampus.FORMATEUR).block();
        autorisations.attribuer(institutionA, "formateur-a2", RoleCampus.FORMATEUR).block();
        autorisations.attribuer(institutionA, "etudiant-a1", RoleCampus.ETUDIANT).block();
        autorisations.attribuer(institutionA, "etudiant-a2", RoleCampus.ETUDIANT).block();
        autorisations.attribuer(institutionB, "admin-b", RoleCampus.ADMINISTRATEUR).block();
        autorisations.attribuer(institutionB, "etudiant-b", RoleCampus.ETUDIANT).block();
    }

    @Test
    void fluxCompletProgrammeClasseRessourceEtIsolation() {
        // 1. Création d'un programme, d'une UE et d'une matière par admin-a dans institution A
        String progA = client.post().uri("/api/campus/programmes")
                .headers(h -> h.setBearerAuth(jeton("admin-a")))
                .header("X-Institution-Id", institutionA.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("intitule", "Master Génie Logiciel", "annee", "2026-2027"))
                .exchange()
                .expectStatus().isCreated()
                .expectBody(Map.class).returnResult().getResponseBody().get("id").toString();

        String ueA = client.post().uri("/api/campus/programmes/{id}/ues", progA)
                .headers(h -> h.setBearerAuth(jeton("admin-a")))
                .header("X-Institution-Id", institutionA.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("code", "INF401", "intitule", "Architecture Distribuée", "credits", 6))
                .exchange()
                .expectStatus().isCreated()
                .expectBody(Map.class).returnResult().getResponseBody().get("id").toString();

        client.post().uri("/api/campus/ues/{ueId}/matieres", ueA)
                .headers(h -> h.setBearerAuth(jeton("admin-a")))
                .header("X-Institution-Id", institutionA.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("formateurId", "formateur-a1", "intitule", "Systèmes Réactifs", "coefficient", 2.0))
                .exchange()
                .expectStatus().isCreated();

        // 2. Publication du programme : il ne peut plus être modifié ensuite (CU13)
        client.post().uri("/api/campus/programmes/{id}/publier", progA)
                .headers(h -> h.setBearerAuth(jeton("admin-a")))
                .header("X-Institution-Id", institutionA.toString())
                .exchange()
                .expectStatus().isOk();

        client.post().uri("/api/campus/programmes/{id}/ues", progA)
                .headers(h -> h.setBearerAuth(jeton("admin-a")))
                .header("X-Institution-Id", institutionA.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("code", "INF402", "intitule", "UE Interdite Après Publication", "credits", 4))
                .exchange()
                .expectStatus().is4xxClientError();

        // Nouvelle version du programme (v2 en BROUILLON) autorise la modification
        Map<?, ?> progV2 = client.post().uri("/api/campus/programmes/{id}/nouvelle-version", progA)
                .headers(h -> h.setBearerAuth(jeton("admin-a")))
                .header("X-Institution-Id", institutionA.toString())
                .exchange()
                .expectStatus().isCreated()
                .expectBody(Map.class).returnResult().getResponseBody();
        assertThat(progV2.get("version")).isEqualTo(2);
        assertThat(progV2.get("etat")).isEqualTo("BROUILLON");

        // 3. Un étudiant ne peut pas créer de programme (403)
        client.post().uri("/api/campus/programmes")
                .headers(h -> h.setBearerAuth(jeton("etudiant-a1")))
                .header("X-Institution-Id", institutionA.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("intitule", "Programme interdit", "annee", "2026-2027"))
                .exchange()
                .expectStatus().isForbidden();

        // 4. Isolation : le programme de A est introuvable (404) depuis institution B
        client.get().uri("/api/campus/programmes/{id}", progA)
                .headers(h -> h.setBearerAuth(jeton("admin-b")))
                .header("X-Institution-Id", institutionB.toString())
                .exchange()
                .expectStatus().isNotFound();

        // 5. Création d'une classe virtuelle par admin-a et affectation de formateur-a1 et etudiant-a1
        String classeA = client.post().uri("/api/campus/classes")
                .headers(h -> h.setBearerAuth(jeton("admin-a")))
                .header("X-Institution-Id", institutionA.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("nom", "M1 GL - Architecture", "anneeAcademique", "2026-2027", "programmeId", progA))
                .exchange()
                .expectStatus().isCreated()
                .expectBody(Map.class).returnResult().getResponseBody().get("id").toString();

        // Validation membre : refus d'ajouter un étudiant d'une autre institution ou avec le mauvais rôle
        client.post().uri("/api/campus/classes/{classeId}/membres", classeA)
                .headers(h -> h.setBearerAuth(jeton("admin-a")))
                .header("X-Institution-Id", institutionA.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("utilisateurId", "etudiant-b", "role", "ETUDIANT"))
                .exchange()
                .expectStatus().is4xxClientError();

        client.post().uri("/api/campus/classes/{classeId}/membres", classeA)
                .headers(h -> h.setBearerAuth(jeton("admin-a")))
                .header("X-Institution-Id", institutionA.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("utilisateurId", "etudiant-a1", "role", "FORMATEUR"))
                .exchange()
                .expectStatus().is4xxClientError();

        // Ajout valide de formateur-a1 et etudiant-a1
        client.post().uri("/api/campus/classes/{classeId}/membres", classeA)
                .headers(h -> h.setBearerAuth(jeton("admin-a")))
                .header("X-Institution-Id", institutionA.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("utilisateurId", "formateur-a1", "role", "FORMATEUR"))
                .exchange()
                .expectStatus().isCreated();

        client.post().uri("/api/campus/classes/{classeId}/membres", classeA)
                .headers(h -> h.setBearerAuth(jeton("admin-a")))
                .header("X-Institution-Id", institutionA.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("utilisateurId", "etudiant-a1", "role", "ETUDIANT"))
                .exchange()
                .expectStatus().isCreated();

        // 6. Un autre formateur (formateur-a2) non affecté à la classe est refusé (403)
        client.post().uri("/api/campus/classes/{classeId}/ressources", classeA)
                .headers(h -> h.setBearerAuth(jeton("formateur-a2")))
                .header("X-Institution-Id", institutionA.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("titre", "Ressource non autorisée", "type", "FICHE_DE_COURS"))
                .exchange()
                .expectStatus().isForbidden();

        // 7. formateur-a1 dépose une ressource (BROUILLON)
        String ressourceId = client.post().uri("/api/campus/classes/{classeId}/ressources", classeA)
                .headers(h -> h.setBearerAuth(jeton("formateur-a1")))
                .header("X-Institution-Id", institutionA.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("titre", "Support Cours 1", "type", "FICHE_DE_COURS"))
                .exchange()
                .expectStatus().isCreated()
                .expectBody(Map.class).returnResult().getResponseBody().get("id").toString();

        // 8. Droits étudiant (CU18) :
        // etudiant-a2 (non membre) ne voit pas la classe et reçoit 403 à la consultation
        Map<?, ?> classesEtudiantA2 = client.get().uri("/api/campus/classes")
                .headers(h -> h.setBearerAuth(jeton("etudiant-a2")))
                .header("X-Institution-Id", institutionA.toString())
                .exchange()
                .expectStatus().isOk()
                .expectBody(Map.class).returnResult().getResponseBody();
        assertThat((List<?>) classesEtudiantA2.get("elements")).isEmpty();

        client.get().uri("/api/campus/classes/{id}", classeA)
                .headers(h -> h.setBearerAuth(jeton("etudiant-a2")))
                .header("X-Institution-Id", institutionA.toString())
                .exchange()
                .expectStatus().isForbidden();

        // etudiant-a1 (membre) voit la classe, mais ne voit PAS la ressource tant qu'elle est en BROUILLON
        Map<?, ?> ressourcesAvantPub = client.get().uri("/api/campus/classes/{classeId}/ressources", classeA)
                .headers(h -> h.setBearerAuth(jeton("etudiant-a1")))
                .header("X-Institution-Id", institutionA.toString())
                .exchange()
                .expectStatus().isOk()
                .expectBody(Map.class).returnResult().getResponseBody();
        assertThat((List<?>) ressourcesAvantPub.get("elements")).isEmpty();

        // Publication par formateur-a1 : la ressource devient visible pour etudiant-a1
        client.post().uri("/api/campus/classes/{classeId}/ressources/{ressourceId}/publier", classeA, ressourceId)
                .headers(h -> h.setBearerAuth(jeton("formateur-a1")))
                .header("X-Institution-Id", institutionA.toString())
                .exchange()
                .expectStatus().isOk();

        Map<?, ?> ressourcesApresPub = client.get().uri("/api/campus/classes/{classeId}/ressources", classeA)
                .headers(h -> h.setBearerAuth(jeton("etudiant-a1")))
                .header("X-Institution-Id", institutionA.toString())
                .exchange()
                .expectStatus().isOk()
                .expectBody(Map.class).returnResult().getResponseBody();
        assertThat((List<?>) ressourcesApresPub.get("elements")).hasSize(1);

        // 9. Isolation : la classe de A est invisible (404) depuis institution B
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