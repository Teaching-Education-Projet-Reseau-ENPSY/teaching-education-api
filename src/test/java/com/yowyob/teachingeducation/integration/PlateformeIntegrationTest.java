package com.yowyob.teachingeducation.integration;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.yowyob.teachingeducation.institutions.application.port.out.InstitutionRepositoryPort;
import com.yowyob.teachingeducation.institutions.domain.Institution;
import com.yowyob.teachingeducation.institutions.domain.TypeInstitution;
import com.yowyob.teachingeducation.kernel.KernelAppel;
import com.yowyob.teachingeducation.kernel.KernelClientProperties;
import com.yowyob.teachingeducation.plateforme.application.port.out.EnvoiNotificationsPort;
import com.yowyob.teachingeducation.plateforme.application.port.out.MetadonneesFichier;
import com.yowyob.teachingeducation.plateforme.application.port.out.StockageFichiersPort;
import com.yowyob.teachingeducation.plateforme.domain.CanalNotification;
import com.yowyob.teachingeducation.plateforme.domain.ModeleNotification;
import com.yowyob.teachingeducation.plateforme.domain.TicketTempsReel;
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
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import reactor.core.publisher.Mono;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "yowyob.kernel.tenant-id=" + PlateformeIntegrationTest.TENANT,
    "teaching.securite.verifier-tenant=true",
    "spring.task.scheduling.enabled=false"
})
class PlateformeIntegrationTest {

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
                    return Mono.just(new MetadonneesFichier(kernelFileId, "formateur-a", TENANT, "application/pdf", 2048));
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
                    if (titre != null && titre.contains("ECHEC")) {
                        return Mono.error(new RuntimeException("kernel down"));
                    }
                    return Mono.just("deliv-test");
                }

                @Override
                public Mono<String> livrerParAdresse(String recipientAddress, ModeleNotification modele,
                        String titre, String corps, Map<String, String> variables) {
                    return Mono.just("deliv-addr-test");
                }

                @Override
                public Mono<TicketTempsReel> ticketTempsReel(KernelAppel appel, String organisationKernelId) {
                    return Mono.just(new TicketTempsReel("wss://kernel.test/realtime/" + organisationKernelId,
                            Instant.now().plusSeconds(60)));
                }
            };
        }
    }

    @Value("${local.server.port}")
    int port;

    @Autowired
    GererAutorisationsUseCase autorisations;

    @Autowired
    InstitutionRepositoryPort institutions;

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
        autorisations.attribuerPlateforme("admin-p", RolePlateforme.ADMINISTRATEUR).block();
    }

    @Test
    void unEtudiantNePeutPasObtenirLeLienDuFichierDUnAutre() {
        String id = rattacher("kf-" + UUID.randomUUID()).get("id").toString();
        client.get().uri("/api/plateforme/fichiers/{id}/lien", id)
                .headers(h -> h.setBearerAuth(jeton("etudiant-a")))
                .header("X-Institution-Id", institutionA.toString())
                .exchange().expectStatus().isNotFound();
    }

    @Test
    void unFichierDUneInstitutionEstInvisibleDepuisUneAutre() {
        String id = rattacher("kf-" + UUID.randomUUID()).get("id").toString();
        client.get().uri("/api/plateforme/fichiers/{id}", id)
                .headers(h -> h.setBearerAuth(jeton("admin-b")))
                .header("X-Institution-Id", institutionB.toString())
                .exchange().expectStatus().isNotFound();
    }

    @Test
    void unUtilisateurSuspenduRecoit403() {
        String cible = "etudiant-suspendu-" + UUID.randomUUID();
        client.post().uri("/api/plateforme/admin/suspensions")
                .headers(h -> h.setBearerAuth(jeton("admin-p")))
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("utilisateurId", cible, "motif", "Abus"))
                .exchange().expectStatus().isCreated();
        client.get().uri("/api/moi").headers(h -> h.setBearerAuth(jeton(cible)))
                .exchange().expectStatus().isForbidden()
                .expectBody().jsonPath("$.code").isEqualTo("COMPTE_SUSPENDU");
    }

    @Test
    void ticketTempsReelUtiliseOrganisationKernelEtRefuseUneAutreOrganisation() {
        String organisation = "org-kernel-" + UUID.randomUUID();
        Institution institution = Institution.inscrire(
                "Institut Ticket", "Cameroun", "TKT-" + institutionA.toString().substring(0, 8),
                TypeInstitution.ECOLE, "Pr T", "ticket-" + institutionA + "@exemple.test",
                "cni-t", List.of("piece.pdf"), true, "admin-a")
                .avecOrganisationKernel(organisation);
        institutions.creer(institution).block();
        autorisations.attribuer(institution.id(), "membre-ticket", RoleCampus.ETUDIANT).block();

        client.post().uri("/api/plateforme/notifications/ticket-temps-reel")
                .headers(h -> h.setBearerAuth(jeton("membre-ticket", organisation)))
                .header("X-Institution-Id", institution.id().toString())
                .exchange().expectStatus().isOk()
                .expectBody()
                .jsonPath("$.webSocketUrl").isEqualTo("wss://kernel.test/realtime/" + organisation);

        client.post().uri("/api/plateforme/notifications/ticket-temps-reel")
                .headers(h -> h.setBearerAuth(jeton("membre-ticket", "org-autre")))
                .header("X-Institution-Id", institution.id().toString())
                .exchange().expectStatus().isForbidden();
    }

    @Test
    void unEchecDEnvoiEstEnregistre() {
        client.post().uri("/api/plateforme/notifications")
                .headers(h -> h.setBearerAuth(jeton("admin-p")))
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("destinataireId", "u2", "modele", "INVITATION_MEMBRE", "titre", "ECHEC kernel",
                        "corps", "x"))
                .exchange().expectStatus().isCreated()
                .expectBody().jsonPath("$.etat").isEqualTo("EN_ATTENTE");
        client.get().uri("/api/plateforme/admin/notifications-echec")
                .headers(h -> h.setBearerAuth(jeton("admin-p")))
                .exchange().expectStatus().isOk();
    }

    @Test
    void unParametreInvalideEstRefuse() {
        client.put().uri("/api/plateforme/admin/parametres/COMMISSION_POURCENT")
                .headers(h -> h.setBearerAuth(jeton("admin-p")))
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("valeur", "150"))
                .exchange().expectStatus().isBadRequest()
                .expectBody().jsonPath("$.code").isEqualTo("PARAMETRE_INVALIDE");
    }

    @Test
    void unNonAdministrateurEstRefuseSurAdmin() {
        client.get().uri("/api/plateforme/admin/journal")
                .headers(h -> h.setBearerAuth(jeton("formateur-a")))
                .header("X-Institution-Id", institutionA.toString())
                .exchange().expectStatus().isForbidden();
    }

    @Test
    void unEtudiantNePeutPasLireLeTableauDeBordCampus() {
        client.get().uri("/api/plateforme/tableaux-de-bord/campus")
                .headers(h -> h.setBearerAuth(jeton("etudiant-a")))
                .header("X-Institution-Id", institutionA.toString())
                .exchange().expectStatus().isForbidden();
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> rattacher(String kernelId) {
        return client.post().uri("/api/plateforme/fichiers")
                .headers(h -> h.setBearerAuth(jeton("formateur-a")))
                .header("X-Institution-Id", institutionA.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("kernelFileId", kernelId, "usage", "JUSTIFICATIF", "nom", "diplome.pdf",
                        "typeMime", "application/pdf", "tailleOctets", 100))
                .exchange().expectStatus().isCreated()
                .expectBody(Map.class).returnResult().getResponseBody();
    }

    private static String jeton(String utilisateur) {
        return jeton(utilisateur, null);
    }

    private static String jeton(String utilisateur, String organisationKernel) {
        try {
            Instant maintenant = Instant.now();
            JWTClaimsSet.Builder claims = new JWTClaimsSet.Builder()
                    .issuer("kernel-core")
                    .subject(utilisateur)
                    .issueTime(Date.from(maintenant))
                    .expirationTime(Date.from(maintenant.plusSeconds(600)))
                    .claim("tenantId", TENANT)
                    .claim("preferredUsername", utilisateur)
                    .claim("email", utilisateur + "@exemple.test")
                    .claim("permissions", List.of());
            if (organisationKernel != null) {
                claims.claim("organizationId", organisationKernel);
            }
            SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(CLE.getKeyID()).build(),
                    claims.build());
            jwt.sign(new RSASSASigner(CLE));
            return jwt.serialize();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    private static RSAKey genererCle() {
        try {
            return new RSAKeyGenerator(2048).keyID("cle-de-test-plateforme").generate();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }
}
