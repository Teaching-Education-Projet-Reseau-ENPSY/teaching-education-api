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
import com.yowyob.teachingeducation.acces.application.port.in.AccorderDroitUseCase;
import com.yowyob.teachingeducation.acces.application.port.in.AccorderDroitUseCase.AccorderDroitCommande;
import com.yowyob.teachingeducation.acces.application.port.out.CatalogueUnitesPort;
import com.yowyob.teachingeducation.acces.application.port.out.CoursDuProgrammePort;
import com.yowyob.teachingeducation.acces.application.port.out.PhaseCampusPort;
import com.yowyob.teachingeducation.acces.domain.DroitAcces;
import com.yowyob.teachingeducation.acces.domain.OrigineDroit;
import com.yowyob.teachingeducation.acces.domain.PhaseCampus;
import com.yowyob.teachingeducation.acces.domain.TypeCible;
import com.yowyob.teachingeducation.acces.domain.UniteRef;
import com.yowyob.teachingeducation.kernel.KernelClientProperties;
import com.yowyob.teachingeducation.shared.autorisation.application.port.in.GererAutorisationsUseCase;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.evenement.EvenementAPublier;
import com.yowyob.teachingeducation.shared.evenement.PublicationEvenements;
import com.yowyob.teachingeducation.shared.evenement.RelaisEvenements;
import com.yowyob.teachingeducation.shared.securite.SecuriteConfiguration;
import com.yowyob.teachingeducation.shared.securite.SecuriteProperties;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.transaction.reactive.TransactionalOperator;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/** Module acces de bout en bout sur PostgreSQL. Ignoré si Docker est absent. */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "yowyob.kernel.tenant-id=" + AccesIntegrationTest.TENANT,
    "teaching.securite.verifier-tenant=true",
    "teaching.evenements.relais-actif=false",
    "spring.task.scheduling.enabled=false"
})
class AccesIntegrationTest {

    static final String TENANT = "tenant-teaching-test";
    static final RSAKey CLE = genererCle();
    static final String COURS_CAMPUS = "cours-campus";
    static final Map<String, UniteRef> UNITES = new ConcurrentHashMap<>();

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
    static class Doublures {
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
        CatalogueUnitesPort catalogueDeTest() {
            return id -> Mono.justOrEmpty(UNITES.get(id));
        }

        @Bean
        @Primary
        PhaseCampusPort phasesDeTest() {
            return institution -> Mono.just(PhaseCampus.ACTIF);
        }

        @Bean
        @Primary
        CoursDuProgrammePort programmesDeTest() {
            return (institution, version) -> Mono.just(List.of(COURS_CAMPUS));
        }
    }

    @Value("${local.server.port}")
    int port;

    @Autowired
    GererAutorisationsUseCase autorisations;

    @Autowired
    PublicationEvenements publication;

    @Autowired
    RelaisEvenements relais;

    @Autowired
    AccorderDroitUseCase accorder;

    @Autowired
    TransactionalOperator transaction;

    WebTestClient client;
    UUID institutionA;
    UUID institutionB;
    String etudiant;
    String uniteCampus;

    @BeforeEach
    void preparer() {
        client = WebTestClient.bindToServer().baseUrl("http://localhost:" + port)
                .responseTimeout(Duration.ofSeconds(20)).build();
        institutionA = UUID.randomUUID();
        institutionB = UUID.randomUUID();
        etudiant = "etudiant-" + UUID.randomUUID();
        uniteCampus = UUID.randomUUID().toString();
        UNITES.put(uniteCampus, new UniteRef(uniteCampus, COURS_CAMPUS, institutionA, false, null));
        autorisations.attribuer(institutionA, etudiant, RoleCampus.ETUDIANT).block();
        autorisations.attribuer(institutionB, etudiant, RoleCampus.ETUDIANT).block();
    }

    @Test
    void unEtudiantInscritLitSonCampusEtSeulementAvecLaBonneInstitution() {
        UUID inscription = UUID.randomUUID();
        inscription("creee", inscription, null);

        lire(uniteCampus, institutionA).expectStatus().isOk()
                .expectBody().jsonPath("$.autorisee").isEqualTo(true);
        lire(uniteCampus, null).expectStatus().isBadRequest()
                .expectBody().jsonPath("$.code").isEqualTo("INSTITUTION_MANQUANTE");
        lire(uniteCampus, institutionB).expectStatus().isNotFound();
    }

    @Test
    void unEtudiantSuspenduPuisReactiveRetrouveSonAcces() {
        UUID inscription = UUID.randomUUID();
        Instant depuis = Instant.parse("2027-01-10T08:00:00Z");
        inscription("creee", inscription, null);

        inscription("suspendue", inscription, depuis);
        lire(uniteCampus, institutionA).expectBody().jsonPath("$.autorisee").isEqualTo(false);

        inscription("reactivee", inscription, depuis.plusSeconds(3600));
        lire(uniteCampus, institutionA).expectBody().jsonPath("$.autorisee").isEqualTo(true);
    }

    @Test
    void uneInscriptionRetireeAvantSaCreationNOuvreRien() {
        UUID inscription = UUID.randomUUID();
        inscription("retiree", inscription, null);
        inscription("creee", inscription, null);

        lire(uniteCampus, institutionA).expectBody().jsonPath("$.autorisee").isEqualTo(false);
    }

    @Test
    void deuxDemandesSimultaneesDansUneTransactionRendentLeMemeDroit() {
        AccorderDroitCommande commande = new AccorderDroitCommande(etudiant, TypeCible.UNITE,
                UUID.randomUUID().toString(), null, OrigineDroit.ACHAT, UUID.randomUUID().toString(), null, null);
        Mono<DroitAcces> demande = transaction.transactional(accorder.accorder(commande))
                .subscribeOn(Schedulers.parallel());

        List<UUID> ids = Mono.zip(demande, demande, (a, b) -> List.of(a.id(), b.id()))
                .block(Duration.ofSeconds(20));

        assertThat(ids.get(0)).isEqualTo(ids.get(1));
    }

    @Test
    void uneUniteInconnueDonne404() {
        lire(UUID.randomUUID().toString(), null).expectStatus().isNotFound()
                .expectBody().jsonPath("$.code").isEqualTo("RESSOURCE_INTROUVABLE");
    }

    // ------------------------------------------------------------------ outils

    private void inscription(String fait, UUID inscriptionId, Instant depuis) {
        Map<String, Object> charge = new java.util.HashMap<>();
        charge.put("inscriptionId", inscriptionId);
        charge.put("institutionId", institutionA);
        charge.put("etudiantId", etudiant);
        charge.put("programmeVersionId", UUID.randomUUID());
        if (depuis != null) {
            charge.put("depuis", depuis.toString());
        }
        publication.publier(EvenementAPublier.de("campus.inscription." + fait,
                "inscription-" + fait + ":" + inscriptionId + ":" + depuis, institutionA, charge)).block();
        relais.relayer().block();
    }

    private WebTestClient.ResponseSpec lire(String uniteId, UUID institution) {
        return client.get().uri("/api/acces/unites/{id}/autorisation", uniteId)
                .headers(h -> {
                    h.setBearerAuth(jeton(etudiant));
                    if (institution != null) {
                        h.set("X-Institution-Id", institution.toString());
                    }
                })
                .exchange();
    }

    private static String jeton(String utilisateur) {
        return jeton(utilisateur, TENANT, "kernel-core");
    }

    /** Jeton au format du Kernel Yowyob (mêmes claims). */
    private static String jeton(String utilisateur, String tenant, String emetteur) {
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
            return new RSAKeyGenerator(2048).keyID("cle-de-test").generate();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }
}
