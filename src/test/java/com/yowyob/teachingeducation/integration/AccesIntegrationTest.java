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
import com.yowyob.teachingeducation.acces.application.port.out.PrixUnitesPort;
import com.yowyob.teachingeducation.acces.application.port.out.StructureUnitesPort;
import com.yowyob.teachingeducation.acces.application.port.out.StructureUnitesPort.StructureUnite;
import com.yowyob.teachingeducation.acces.domain.DroitAcces;
import com.yowyob.teachingeducation.acces.domain.OrigineDroit;
import com.yowyob.teachingeducation.acces.domain.PhaseCampus;
import com.yowyob.teachingeducation.acces.domain.TypeCible;
import com.yowyob.teachingeducation.acces.domain.UniteRef;
import com.yowyob.teachingeducation.institutions.application.port.in.LireOrganisationInstitutionUseCase;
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
import reactor.core.publisher.Flux;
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
    static final Map<String, StructureUnite> STRUCTURES = new ConcurrentHashMap<>();
    static final Map<String, Long> PRIX = new ConcurrentHashMap<>();
    static final Map<String, UUID> ORGANISATIONS = new ConcurrentHashMap<>();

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
        StructureUnitesPort structuresDeTest() {
            return new StructureUnitesPort() {
                @Override
                public Mono<StructureUnite> unite(String uniteId) {
                    return Mono.justOrEmpty(STRUCTURES.get(uniteId));
                }

                @Override
                public Flux<StructureUnite> unitesDuCours(String coursId) {
                    return Flux.fromIterable(STRUCTURES.values()).filter(u -> u.coursId().equals(coursId));
                }
            };
        }

        @Bean
        @Primary
        LireOrganisationInstitutionUseCase organisationsDeTest() {
            return organisation -> Mono.justOrEmpty(ORGANISATIONS.get(organisation));
        }

        @Bean
        @Primary
        PrixUnitesPort prixDeTest() {
            return ids -> Mono.just(Map.copyOf(PRIX));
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


    @Test
    void unAcheteurSuitSaProgressionEtLaVoitDansMesAchats() {
        String unite = UUID.randomUUID().toString();
        String cours = "cours-" + UUID.randomUUID();
        UNITES.put(unite, new UniteRef(unite, cours, null, false, null));
        STRUCTURES.put(unite, new StructureUnite(unite, cours, 4, true, true));
        PRIX.put(unite, 3000L);

        // Sans droit : pas de progression.
        poster("/api/acces/unites/" + unite + "/progression/elements", "{\"elements\":[1]}")
                .expectStatus().isForbidden();

        String paiement = UUID.randomUUID().toString();
        accorder.accorder(new AccorderDroitCommande(etudiant, TypeCible.UNITE, unite, null,
                OrigineDroit.ACHAT, paiement, null, null)).block();

        poster("/api/acces/unites/" + unite + "/progression/elements", "{\"elements\":[1,2,2]}")
                .expectStatus().isOk().expectBody().jsonPath("$.elementsConsommes").isEqualTo(2);
        poster("/api/acces/unites/" + unite + "/progression/elements", "{\"elements\":[2]}")
                .expectStatus().isOk().expectBody().jsonPath("$.elementsConsommes").isEqualTo(2);
        poster("/api/acces/unites/" + unite + "/progression/elements", "{\"elements\":[9]}")
                .expectStatus().isBadRequest();

        obtenir("/api/acces/achats").expectStatus().isOk().expectBody()
                .jsonPath("$[0].achatId").isEqualTo(paiement)
                .jsonPath("$[0].progression").isEqualTo(0.5);

        poster("/api/acces/unites/" + unite + "/progression/telechargement", "{\"accord\":false}")
                .expectStatus().isBadRequest().expectBody().jsonPath("$.code").isEqualTo("ACCORD_REQUIS");
        poster("/api/acces/unites/" + unite + "/progression/telechargement", "{\"accord\":true}")
                .expectStatus().isOk().expectBody().jsonPath("$.progression").isEqualTo(1.0);
    }

    @Test
    void unPaiementConvertiEnAvoirEstCrediteUneSeuleFoisPuisUtilise() {
        String paiement = UUID.randomUUID().toString();
        evenementVente("converti_en_avoir", "paiement-avoir:" + paiement,
                Map.of("paiementId", paiement, "acheteurId", etudiant, "montantXaf", 5000));
        evenementVente("converti_en_avoir", "paiement-avoir:" + paiement + ":rejeu",
                Map.of("paiementId", paiement, "acheteurId", etudiant, "montantXaf", 5000));
        obtenir("/api/acces/avoir").expectStatus().isOk().expectBody().jsonPath("$.soldeXaf").isEqualTo(5000);

        String achat = UUID.randomUUID().toString();
        evenementVente("confirme", "paiement-confirme:" + achat, Map.of("paiementId", achat,
                "acheteurId", etudiant, "avoirUtiliseXaf", 2000, "sousCommandes", List.of()));
        obtenir("/api/acces/avoir").expectStatus().isOk().expectBody().jsonPath("$.soldeXaf").isEqualTo(3000);
    }

    @Test
    void unSequestreLibereAlimenteLeReleveDuVendeurUneSeuleFois() {
        String sequestre = UUID.randomUUID().toString();
        Map<String, Object> charge = Map.of("sequestreId", sequestre, "vendeurId", etudiant, "montantXaf", 2500,
                "partVendeurXaf", 2375, "partPlateformeXaf", 125);
        evenementVente("sequestre.libere", "sequestre-libere:" + sequestre, charge);
        evenementVente("sequestre.libere", "sequestre-libere:" + sequestre + ":rejeu", charge);

        obtenir("/api/acces/revenus/vendeurs/" + etudiant).expectStatus().isOk()
                .expectBody().jsonPath("$.chiffreAffairesXaf").isEqualTo(2375);
        // Le relevé d'un autre vendeur et celui de la plateforme sont réservés à l'administration.
        obtenir("/api/acces/revenus/vendeurs/autre-vendeur").expectStatus().isForbidden();
        obtenir("/api/acces/revenus/plateforme").expectStatus().isForbidden();

        evenementVente("rembourse", "paiement-rembourse:" + sequestre, Map.of("paiementId",
                UUID.randomUUID().toString(), "acheteurId", "x", "sequestreId", sequestre, "motif", "ANNULATION"));
        obtenir("/api/acces/revenus/vendeurs/" + etudiant).expectStatus().isOk()
                .expectBody().jsonPath("$.chiffreAffairesXaf").isEqualTo(0);
    }

    @Test
    void unRemboursementRevoqueLeDroitAchatEtRestitueLAvoirUtilise() {
        String unite = UUID.randomUUID().toString();
        UNITES.put(unite, new UniteRef(unite, "cours-" + UUID.randomUUID(), null, false, null));
        String paiement = UUID.randomUUID().toString();
        evenementVente("converti_en_avoir", "paiement-avoir:" + UUID.randomUUID(),
                Map.of("paiementId", UUID.randomUUID().toString(), "acheteurId", etudiant, "montantXaf", 5000));
        evenementVente("confirme", "paiement-confirme:" + paiement, Map.of("paiementId", paiement,
                "acheteurId", etudiant, "avoirUtiliseXaf", 2000,
                "sousCommandes", List.of(Map.of("vendeurId", "v", "montantXaf", 2000, "unites", List.of(unite)))));
        obtenir("/api/acces/unites/" + unite + "/autorisation").expectStatus().isOk()
                .expectBody().jsonPath("$.autorisee").isEqualTo(true);
        obtenir("/api/acces/avoir").expectBody().jsonPath("$.soldeXaf").isEqualTo(3000);

        evenementVente("rembourse", "paiement-rembourse:" + paiement, Map.of("paiementId", paiement,
                "acheteurId", etudiant, "motif", "ANNULATION", "avoirRestitueXaf", 2000));
        evenementVente("rembourse", "paiement-rembourse:" + paiement + ":rejeu", Map.of("paiementId",
                paiement, "acheteurId", etudiant, "motif", "ANNULATION", "avoirRestitueXaf", 2000));

        obtenir("/api/acces/unites/" + unite + "/autorisation").expectStatus().isOk()
                .expectBody().jsonPath("$.autorisee").isEqualTo(false);
        obtenir("/api/acces/avoir").expectBody().jsonPath("$.soldeXaf").isEqualTo(5000);
    }

    @Test
    void leReleveDUneInstitutionEstReserveASonAdministrateur() {
        String organisation = "org-" + UUID.randomUUID();
        ORGANISATIONS.put(organisation, institutionA);

        // L'étudiant est membre de l'institution (rôle ETUDIANT) : 403.
        obtenir("/api/acces/revenus/vendeurs/" + organisation).expectStatus().isForbidden();

        autorisations.attribuer(institutionA, etudiant, RoleCampus.ADMINISTRATEUR).block();
        obtenir("/api/acces/revenus/vendeurs/" + organisation).expectStatus().isOk()
                .expectBody().jsonPath("$.chiffreAffairesXaf").isEqualTo(0);
    }

    @Test
    void laProgressionExigeLeDroitDeLectureCommeLesEcritures() {
        String unite = UUID.randomUUID().toString();
        String cours = "cours-" + UUID.randomUUID();
        UNITES.put(unite, new UniteRef(unite, cours, null, false, null));
        STRUCTURES.put(unite, new StructureUnite(unite, cours, 4, true, true));

        obtenir("/api/acces/unites/" + unite + "/progression").expectStatus().isForbidden();

        accorder.accorder(new AccorderDroitCommande(etudiant, TypeCible.UNITE, unite, null,
                OrigineDroit.ACHAT, UUID.randomUUID().toString(), null, null)).block();
        obtenir("/api/acces/unites/" + unite + "/progression").expectStatus().isOk()
                .expectBody().jsonPath("$.elementsConsommes").isEqualTo(0);
    }

    @Test
    void leControleDuRegistreEstReserveAuxAdministrateurs() {
        obtenir("/api/acces/registre/controle").expectStatus().isForbidden();
    }

    private void evenementVente(String fait, String cle, Map<String, Object> charge) {
        evenement(fait.startsWith("sequestre.") ? "vente." + fait : "vente.paiement." + fait, cle, charge);
    }

    private void evenement(String type, String cle, Map<String, Object> charge) {
        publication.publier(EvenementAPublier.de(type, cle, institutionA, charge)).block();
        relais.relayer().block();
    }

    private WebTestClient.ResponseSpec obtenir(String uri) {
        return client.get().uri(uri).headers(h -> h.setBearerAuth(jeton(etudiant))).exchange();
    }

    private WebTestClient.ResponseSpec poster(String uri, String json) {
        return client.post().uri(uri)
                .headers(h -> h.setBearerAuth(jeton(etudiant)))
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .bodyValue(json)
                .exchange();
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
