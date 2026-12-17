package com.yowyob.teachingeducation.evaluation;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.yowyob.teachingeducation.evaluation.adapter.out.campus.InscriptionsCampusSimuleAdapter;
import com.yowyob.teachingeducation.evaluation.adapter.out.campus.StructureAcademiqueSimuleeAdapter;
import com.yowyob.teachingeducation.evaluation.domain.StructureSemestre;
import com.yowyob.teachingeducation.kernel.FileKernelClient;
import com.yowyob.teachingeducation.kernel.KernelAppel;
import com.yowyob.teachingeducation.kernel.KernelClientProperties;
import com.yowyob.teachingeducation.plateforme.application.port.out.MetadonneesFichier;
import com.yowyob.teachingeducation.plateforme.application.port.out.StockageFichiersPort;
import com.yowyob.teachingeducation.shared.autorisation.application.port.in.GererAutorisationsUseCase;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.securite.SecuriteConfiguration;
import com.yowyob.teachingeducation.shared.securite.SecuriteProperties;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import reactor.core.publisher.Mono;

/**
 * Socle des tests d'intégration du module evaluation (M5) : PostgreSQL réel (Testcontainers, démarré une
 * seule fois pour toutes les classes), Liquibase, jetons signés avec une clé de test et FILE simulé.
 * Les tests sont ignorés sans Docker.
 */
@Testcontainers(disabledWithoutDocker = true)
@Import(EvaluationTestBase.ConfigurationDeTest.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "yowyob.kernel.tenant-id=" + EvaluationTestBase.TENANT,
    "teaching.securite.verifier-tenant=true",
    "teaching.evenements.relais-actif=false"
})
abstract class EvaluationTestBase {

    static final String TENANT = "tenant-eval-test";
    static final RSAKey CLE = genererCle();
    static final PostgreSQLContainer POSTGRES = demarrerBase();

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
    static class ConfigurationDeTest {
        @Bean
        @Primary
        ReactiveJwtDecoder decodeurDeTest(SecuriteProperties proprietes, KernelClientProperties kernel)
                throws JOSEException {
            NimbusReactiveJwtDecoder decodeur = NimbusReactiveJwtDecoder.withPublicKey(CLE.toRSAPublicKey()).build();
            decodeur.setJwtValidator(SecuriteConfiguration.validateurs(proprietes, kernel.tenantId()));
            return decodeur;
        }

        /** Dépôt au core FILE simulé : réponse enveloppée comme la spécification OpenAPI du Kernel. */
        @Bean
        @Primary
        FileKernelClient fileKernelDeTest() {
            return new FileKernelClient(WebClient.create()) {
                @Override
                @SuppressWarnings("unchecked")
                public <T> Mono<T> post(String chemin, Object corps, Class<T> type, KernelAppel appel) {
                    return Mono.just((T) Map.of("success", true, "data", Map.of("id", "kernel-" + UUID.randomUUID())));
                }
            };
        }

        /** Le core FILE n'est pas joignable en test : métadonnées et lien signé sont simulés. */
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
                    return Mono.just(new MetadonneesFichier(kernelFileId, null, TENANT, "application/pdf", 2048));
                }
            };
        }
    }

    @Value("${local.server.port}")
    int port;

    @Autowired
    GererAutorisationsUseCase autorisations;
    @Autowired
    StructureAcademiqueSimuleeAdapter structures;
    @Autowired
    InscriptionsCampusSimuleAdapter campus;

    WebTestClient client;
    UUID institutionA;
    UUID institutionB;

    @BeforeEach
    void preparerBase() {
        client = WebTestClient.bindToServer().baseUrl("http://localhost:" + port)
                .responseTimeout(Duration.ofSeconds(20)).build();
        structures.reinitialiser();
        campus.reinitialiser();
        institutionA = UUID.randomUUID();
        institutionB = UUID.randomUUID();
        autorisations.attribuer(institutionA, "admin-a", RoleCampus.ADMINISTRATEUR).block();
        autorisations.attribuer(institutionA, "formateur-a", RoleCampus.FORMATEUR).block();
        autorisations.attribuer(institutionA, "etudiant-a", RoleCampus.ETUDIANT).block();
        autorisations.attribuer(institutionA, "etudiant-b", RoleCampus.ETUDIANT).block();
        autorisations.attribuer(institutionB, "admin-b", RoleCampus.ADMINISTRATEUR).block();
    }

    /** Un semestre d'une UE de 6 crédits et d'une matière, publié par M4 (simulé). */
    Semestre publierSemestre(boolean cloture) {
        Semestre s = new Semestre(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
        structures.publierStructure(new StructureSemestre(institutionA, s.programme(), s.semestre(), "Semestre 1",
                cloture, cloture ? Instant.now() : null, List.of(new StructureSemestre.UniteEnseignement(
                        s.ue(), "UE1", "Réseaux", 6, List.of(new StructureSemestre.MatiereAcademique(
                                s.matiere(), "M1", "TCP/IP", BigDecimal.ONE))))));
        return s;
    }

    record Semestre(UUID programme, UUID semestre, UUID ue, UUID matiere) {
    }

    String creerEvaluation(String utilisateur, Semestre s, String type, Map<String, Object> options) {
        Map<String, Object> corps = new java.util.HashMap<>(Map.of(
                "programmeVersionId", s.programme(),
                "semestreId", s.semestre(),
                "ueId", s.ue(),
                "matiereId", s.matiere(),
                "titre", "Évaluation " + type,
                "type", type,
                "bareme", 20,
                "coefficient", 1,
                "dateEvaluation", Instant.now().toString()));
        corps.putAll(options);
        return id(appeler("POST", "/api/evaluation/evaluations", utilisateur, institutionA, corps)
                .expectStatus().isCreated());
    }

    WebTestClient.ResponseSpec appeler(String methode, String uri, String utilisateur, UUID institution, Object corps) {
        WebTestClient.RequestBodySpec requete = client.method(org.springframework.http.HttpMethod.valueOf(methode))
                .uri(uri)
                .headers(h -> h.setBearerAuth(jeton(utilisateur)))
                .header("X-Institution-Id", institution.toString());
        if (corps == null) {
            return requete.exchange();
        }
        return requete.contentType(MediaType.APPLICATION_JSON).bodyValue(corps).exchange();
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> corps(WebTestClient.ResponseSpec reponse) {
        return reponse.expectBody(Map.class).returnResult().getResponseBody();
    }

    static String id(WebTestClient.ResponseSpec reponse) {
        return corps(reponse).get("id").toString();
    }

    static String jeton(String sujet) {
        try {
            JWTClaimsSet claims = new JWTClaimsSet.Builder()
                    .subject(sujet)
                    .issuer("kernel-core")
                    .claim("tenantId", TENANT)
                    .expirationTime(Date.from(Instant.now().plusSeconds(300)))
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
            return new RSAKeyGenerator(2048).keyID("eval-test").generate();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    private static PostgreSQLContainer demarrerBase() {
        PostgreSQLContainer conteneur = new PostgreSQLContainer("postgres:16-alpine");
        conteneur.start();
        return conteneur;
    }
}
