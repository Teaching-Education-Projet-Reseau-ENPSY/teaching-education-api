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
import com.yowyob.teachingeducation.shared.securite.SecuriteConfiguration;
import com.yowyob.teachingeducation.shared.securite.SecuriteProperties;
import com.yowyob.teachingeducation.vente.application.port.in.SuivreCatalogueUseCase;
import com.yowyob.teachingeducation.vente.application.port.in.TraiterPaiementsUseCase;
import com.yowyob.teachingeducation.vente.domain.CoursVendable;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpStatus;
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

/**
 * Module vente sur une vraie base (contrat docs/contrats/vente.yaml), prestataire simulé : parcours
 * d'achat complet, idempotence des confirmations (T11), réservation des unités, avoir, expiration.
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "yowyob.kernel.tenant-id=" + VenteIntegrationTest.TENANT,
    "teaching.securite.verifier-tenant=true",
    "teaching.evenements.relais-actif=false",
    "teaching.vente.mode-paiement=SIMULE",
    "teaching.vente.taches-actives=false",
    "spring.task.scheduling.enabled=false"
})
class VenteIntegrationTest {

    static final String TENANT = "tenant-teaching-test";
    static final RSAKey CLE = genererCle();
    static final String NUMERO_OK = "677123456";
    static final String NUMERO_REFUS = "600000000";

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
    SuivreCatalogueUseCase catalogue;

    @Autowired
    TraiterPaiementsUseCase traitements;

    @Autowired
    DatabaseClient base;

    WebTestClient client;
    String vendeur;
    String awa;
    String bob;
    UUID cours;
    UUID a;
    UUID b;
    UUID c;

    @BeforeEach
    void publierUnCours() {
        client = WebTestClient.bindToServer().baseUrl("http://localhost:" + port)
                .responseTimeout(Duration.ofSeconds(20)).build();
        vendeur = "vendeur-" + UUID.randomUUID();
        awa = "awa-" + UUID.randomUUID();
        bob = "bob-" + UUID.randomUUID();
        cours = UUID.randomUUID();
        a = UUID.randomUUID();
        b = UUID.randomUUID();
        c = UUID.randomUUID();
        catalogue.coursPublie(new CoursVendable(cours, vendeur, 1, true, Set.of(a, b, c))).block();
        client.put().uri("/api/vente/cours/{c}/offre", cours)
                .headers(h -> h.setBearerAuth(jeton(vendeur)))
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("prixComplet", 12_000, "unites", List.of(
                        Map.of("uniteId", a, "prixBase", 8_000),
                        Map.of("uniteId", b, "prixBase", 4_000),
                        Map.of("uniteId", c, "prixBase", 4_000))))
                .exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.enVente").isEqualTo(true).jsonPath("$.version").isEqualTo(1);
    }

    // ------------------------------------------------------------------ outils

    private String devis(String qui, Object... unites) {
        return client.post().uri("/api/vente/devis")
                .headers(h -> h.setBearerAuth(jeton(qui)))
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("articles", List.of(Map.of("coursId", cours, "uniteIds", List.of(unites)))))
                .exchange().expectStatus().isCreated()
                .expectBody(Map.class).returnResult().getResponseBody().get("id").toString();
    }

    private WebTestClient.ResponseSpec commander(String qui, String devisId) {
        return client.post().uri("/api/vente/commandes")
                .headers(h -> h.setBearerAuth(jeton(qui)))
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("devisId", devisId))
                .exchange();
    }

    private String commande(String qui, Object... unites) {
        return commander(qui, devis(qui, unites)).expectStatus().isCreated()
                .expectBody(Map.class).returnResult().getResponseBody().get("id").toString();
    }

    private WebTestClient.ResponseSpec payer(String qui, String commandeId, String numero) {
        return client.post().uri("/api/vente/commandes/{id}/paiements", commandeId)
                .headers(h -> h.setBearerAuth(jeton(qui)))
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("operateur", "MTN", "numero", numero))
                .exchange();
    }

    private String paiement(String qui, String commandeId, String numero) {
        return payer(qui, commandeId, numero).expectStatus().isCreated()
                .expectBody(Map.class).returnResult().getResponseBody().get("id").toString();
    }

    private WebTestClient.BodyContentSpec verifier(String qui, String paiementId) {
        return client.post().uri("/api/vente/paiements/{id}/verification", paiementId)
                .headers(h -> h.setBearerAuth(jeton(qui)))
                .exchange().expectStatus().isOk().expectBody();
    }

    private long compter(String sql, Object valeur) {
        return base.sql(sql).bind("v", valeur).map(l -> l.get("n", Long.class)).one().block();
    }

    // ------------------------------------------------------------------ parcours

    @Test
    void lOffreEstPubliqueSansJeton() {
        client.get().uri("/api/public/vente/cours/{c}/offre", cours).exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.prixComplet").isEqualTo(12_000)
                .jsonPath("$.sommePrixBase").isEqualTo(16_000)
                .jsonPath("$.unites.length()").isEqualTo(3);
    }

    @Test
    void seulLeVendeurFixeLesPrix() {
        client.put().uri("/api/vente/cours/{c}/offre", cours)
                .headers(h -> h.setBearerAuth(jeton(bob)))
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("prixComplet", 1_000, "unites", List.of(Map.of("uniteId", a, "prixBase", 1_000))))
                .exchange().expectStatus().isForbidden();
    }

    @Test
    void unAchatCompletDuDevisALaFacture() {
        String devisId = devis(awa, a);
        String commandeId = commander(awa, devisId).expectStatus().isCreated()
                .expectBody(Map.class).returnResult().getResponseBody().get("id").toString();
        // Valider deux fois le même devis rend la même commande.
        commander(awa, devisId).expectStatus().isOk().expectBody().jsonPath("$.id").isEqualTo(commandeId);

        String paiementId = paiement(awa, commandeId, NUMERO_OK);
        payer(awa, commandeId, NUMERO_OK).expectStatus().isOk().expectBody().jsonPath("$.id").isEqualTo(paiementId);

        verifier(awa, paiementId)
                .jsonPath("$.etat").isEqualTo("CONFIRME")
                .jsonPath("$.etatCommande").isEqualTo("PAYEE")
                .jsonPath("$.numeroMasque").isEqualTo("6•••••456");

        client.get().uri("/api/vente/commandes/{id}/facture", commandeId)
                .headers(h -> h.setBearerAuth(jeton(awa)))
                .exchange().expectStatus().isOk()
                .expectBody()
                .jsonPath("$.montantPaye").isEqualTo(8_000)
                .jsonPath("$.numero").exists();
        assertThat(compter("SELECT count(*) AS n FROM vente_facture WHERE commande_id = :v AND numero LIKE 'FV-%'",
                UUID.fromString(commandeId))).isEqualTo(1);

        // Le suivant bénéficie de la remise : B ne coûte plus 4 000.
        client.post().uri("/api/vente/devis")
                .headers(h -> h.setBearerAuth(jeton(awa)))
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("articles", List.of(Map.of("coursId", cours, "coursComplet", true))))
                .exchange().expectStatus().isCreated()
                .expectBody().jsonPath("$.total").isEqualTo(4_000);
    }

    @Test
    void cinqConfirmationsNeCreentQuUnEvenementEtUneFacture() {
        String commandeId = commande(awa, a);
        String paiementId = paiement(awa, commandeId, NUMERO_OK);

        for (int i = 0; i < 5; i++) {
            verifier(awa, paiementId).jsonPath("$.etat").isEqualTo("CONFIRME");
        }

        assertThat(compter("SELECT count(*) AS n FROM socle_evenement_sortant WHERE cle_idempotence = :v",
                "paiement-confirme:" + paiementId)).isEqualTo(1);
        assertThat(compter("SELECT count(*) AS n FROM vente_facture WHERE commande_id = :v",
                UUID.fromString(commandeId))).isEqualTo(1);
        assertThat(compter("SELECT count(*) AS n FROM vente_reservation WHERE commande_id = :v",
                UUID.fromString(commandeId))).isZero();
    }

    @Test
    void deuxCommandesEnCoursNeReserventPasLaMemeUnite() {
        String premier = devis(awa, a);
        String second = devis(awa, a, b);
        commander(awa, premier).expectStatus().isCreated();

        commander(awa, second).expectStatus().isEqualTo(HttpStatus.CONFLICT)
                .expectBody().jsonPath("$.code").isEqualTo("UNITE_DEJA_RESERVEE");
        // La transaction annulée ne laisse ni commande ni réservation pour le second devis.
        assertThat(compter("SELECT count(*) AS n FROM vente_commande WHERE devis_id = :v", UUID.fromString(second)))
                .isZero();
    }

    @Test
    void unRefusFaitEchouerLaCommandeEtLibereLesUnites() {
        String commandeId = commande(awa, a);
        String paiementId = paiement(awa, commandeId, NUMERO_REFUS);

        verifier(awa, paiementId)
                .jsonPath("$.etat").isEqualTo("ECHOUE")
                .jsonPath("$.etatCommande").isEqualTo("ECHOUEE");
        assertThat(compter("SELECT count(*) AS n FROM vente_reservation WHERE commande_id = :v",
                UUID.fromString(commandeId))).isZero();
        // L'unité peut de nouveau être commandée.
        commande(awa, a);
    }

    @Test
    void lesAchatsDUnAutreSontIntrouvables() {
        String commandeId = commande(awa, a);

        client.get().uri("/api/vente/commandes/{id}", commandeId)
                .headers(h -> h.setBearerAuth(jeton(bob)))
                .exchange().expectStatus().isNotFound();
        payer(bob, commandeId, NUMERO_OK).expectStatus().isNotFound();
    }

    @Test
    void uneCommandeCouverteParLAvoirEstPayeeDEmblee() {
        base.sql("""
                        INSERT INTO vente_avoir_mouvement (id, acheteur_id, montant, commande_id, paiement_id, motif, cree_le)
                        VALUES (:id, :a, 10000, :c, :p, 'DEBIT_NON_HONORE', now())
                        """)
                .bind("id", UUID.randomUUID()).bind("a", awa).bind("c", UUID.randomUUID()).bind("p", UUID.randomUUID())
                .then().block();

        commander(awa, devis(awa, a)).expectStatus().isCreated()
                .expectBody()
                .jsonPath("$.etat").isEqualTo("PAYEE")
                .jsonPath("$.avoirUtilise").isEqualTo(8_000)
                .jsonPath("$.montantAPayer").isEqualTo(0);
        client.get().uri("/api/vente/avoir").headers(h -> h.setBearerAuth(jeton(awa)))
                .exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.solde").isEqualTo(2_000);
    }

    @Test
    void uneCommandeNonPayeeExpireEtRendSesUnites() {
        String commandeId = commande(awa, a);
        base.sql("UPDATE vente_commande SET expire_le = :t WHERE id = :id")
                .bind("t", Instant.now().minusSeconds(60)).bind("id", UUID.fromString(commandeId)).then().block();

        traitements.expirerCommandes().block();

        client.get().uri("/api/vente/commandes/{id}", commandeId)
                .headers(h -> h.setBearerAuth(jeton(awa)))
                .exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.etat").isEqualTo("EXPIREE");
        payer(awa, commandeId, NUMERO_OK).expectStatus().isEqualTo(HttpStatus.CONFLICT)
                .expectBody().jsonPath("$.code").isEqualTo("COMMANDE_NON_PAYABLE");
    }

    @Test
    void unPrixHorsContraintesEstRefuse422() {
        client.put().uri("/api/vente/cours/{c}/offre", cours)
                .headers(h -> h.setBearerAuth(jeton(vendeur)))
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("prixComplet", 20_000, "unites", List.of(
                        Map.of("uniteId", a, "prixBase", 8_000),
                        Map.of("uniteId", b, "prixBase", 4_000),
                        Map.of("uniteId", c, "prixBase", 4_000))))
                .exchange().expectStatus().isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT)
                .expectBody().jsonPath("$.code").isEqualTo("PRIX_COMPLET_TROP_HAUT");
    }

    // ------------------------------------------------------------------ jetons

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
            return new RSAKeyGenerator(2048).keyID("cle-de-test-vente").generate();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }
}
