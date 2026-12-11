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
import com.yowyob.teachingeducation.vente.application.port.out.PrestatairePaiementPort;
import com.yowyob.teachingeducation.vente.domain.CoursVendable;
import com.yowyob.teachingeducation.vente.domain.EtatPrestataire;
import com.yowyob.teachingeducation.vente.domain.Paiement;
import com.yowyob.teachingeducation.vente.domain.ResultatPrestataire;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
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
    "teaching.securite.administrateurs-initiaux=" + VenteIntegrationTest.ADMIN,
    "spring.task.scheduling.enabled=false"
})
class VenteIntegrationTest {

    static final String TENANT = "tenant-teaching-test";
    static final RSAKey CLE = genererCle();
    static final String NUMERO_OK = "677123456";
    static final String NUMERO_REFUS = "600000000";
    static final String NUMERO_INCOHERENT = "600000002";
    static final String ADMIN = "admin-vente-test";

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

    /**
     * Prestataire de test, prioritaire sur le simulé : il compte ses appels par paiement, ralentit la
     * création de session (pour provoquer les courses) et laisse « sans nouvelle » les numéros de
     * {@link #EN_ATTENTE}.
     */
    static final class PrestataireDeTest implements PrestatairePaiementPort {
        static final Set<String> EN_ATTENTE = ConcurrentHashMap.newKeySet();
        static final Map<String, AtomicInteger> SESSIONS = new ConcurrentHashMap<>();
        static final Map<String, AtomicInteger> DEBITS = new ConcurrentHashMap<>();

        @Override
        public Mono<String> creerSession(Paiement paiement, String libelle) {
            return Mono.delay(Duration.ofMillis(300))
                    .map(t -> {
                        SESSIONS.computeIfAbsent(paiement.cleIdempotence(), k -> new AtomicInteger()).incrementAndGet();
                        return "test-" + paiement.cleIdempotence();
                    });
        }

        @Override
        public Mono<Void> demanderDebit(Paiement paiement) {
            return Mono.fromRunnable(() ->
                    DEBITS.computeIfAbsent(paiement.cleIdempotence(), k -> new AtomicInteger()).incrementAndGet());
        }

        @Override
        public Mono<ResultatPrestataire> consulter(Paiement paiement) {
            String numero = paiement.numero() == null ? "" : paiement.numero();
            if (EN_ATTENTE.contains(numero)) {
                return Mono.just(ResultatPrestataire.enCours());
            }
            EtatPrestataire etat = NUMERO_REFUS.equals(numero) ? EtatPrestataire.ECHOUE : EtatPrestataire.CONFIRME;
            long ecart = NUMERO_INCOHERENT.equals(numero) ? 1 : 0;
            return Mono.just(new ResultatPrestataire(etat, paiement.montant() + ecart, paiement.devise(),
                    paiement.cleIdempotence()));
        }
    }

    @TestConfiguration
    static class Doubles {
        @Bean
        @Primary
        PrestatairePaiementPort prestataireDeTest() {
            return new PrestataireDeTest();
        }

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
    void uneSeuleCommandeEnAttenteParCours() {
        // Point 5 de la revue : sans cette règle, des commandes d'une unité créées avant d'en payer
        // une seule dépassaient ensemble le prix du cours complet.
        String premier = devis(awa, a);
        String second = devis(awa, b);
        commander(awa, premier).expectStatus().isCreated();

        commander(awa, second).expectStatus().isEqualTo(HttpStatus.CONFLICT)
                .expectBody().jsonPath("$.code").isEqualTo("COMMANDE_EN_COURS");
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

    @Test
    void unDoubleClicNeDeclencheQuUneDemandeDeDebit() {
        // Point 7 de la revue : huit demandes simultanées pour la même commande.
        String commandeId = commande(awa, a);
        WebClient web = WebClient.create("http://localhost:" + port);
        String j = jeton(awa);

        List<Integer> statuts = Flux.range(0, 8)
                .flatMap(i -> web.post().uri("/api/vente/commandes/{id}/paiements", commandeId)
                        .headers(h -> h.setBearerAuth(j))
                        .contentType(MediaType.APPLICATION_JSON)
                        .bodyValue(Map.of("operateur", "MTN", "numero", NUMERO_OK))
                        .exchangeToMono(r -> r.releaseBody().thenReturn(r.statusCode().value())), 8)
                .collectList().block(Duration.ofSeconds(30));

        assertThat(statuts).hasSize(8).allMatch(s -> s == 200 || s == 201);
        assertThat(statuts).filteredOn(s -> s == 201).hasSize(1);
        String cle = "commande-" + commandeId;
        assertThat(PrestataireDeTest.SESSIONS.get(cle).get()).isEqualTo(1);
        assertThat(PrestataireDeTest.DEBITS.get(cle).get()).isEqualTo(1);
    }

    @Test
    void deuxConfirmationsSimultaneesNePaientPasDeuxFoisLeMemeCours() {
        // Point 6 de la revue : une commande expirée et une nouvelle, confirmées en même temps.
        for (int essai = 0; essai < 10; essai++) {
            String acheteur = "concurrent-" + UUID.randomUUID();
            String numero = String.format("6770%05d", essai);
            PrestataireDeTest.EN_ATTENTE.add(numero);

            String ancienne = commande(acheteur, a);
            String paiementAncien = paiement(acheteur, ancienne, numero);
            base.sql("UPDATE vente_commande SET expire_le = :t WHERE id = :id")
                    .bind("t", Instant.now().minusSeconds(60)).bind("id", UUID.fromString(ancienne)).then().block();
            traitements.expirerCommandes().block();
            String nouvelle = commande(acheteur, a);
            String paiementNouveau = paiement(acheteur, nouvelle, numero);

            PrestataireDeTest.EN_ATTENTE.remove(numero);
            WebClient web = WebClient.create("http://localhost:" + port);
            String j = jeton(acheteur);
            Flux.just(paiementAncien, paiementNouveau)
                    .flatMap(p -> web.post().uri("/api/vente/paiements/{id}/verification", p)
                            .headers(h -> h.setBearerAuth(j))
                            .exchangeToMono(r -> r.releaseBody().thenReturn(r.statusCode().value())), 2)
                    .collectList().block(Duration.ofSeconds(30));

            assertThat(compter("SELECT count(*) AS n FROM vente_commande WHERE acheteur_id = :v AND etat = 'PAYEE'",
                    acheteur)).as("essai %d : commandes payées", essai).isEqualTo(1);
            assertThat(compter("SELECT count(*) AS n FROM vente_commande WHERE acheteur_id = :v AND etat = 'COMPENSEE'",
                    acheteur)).as("essai %d : commandes compensées", essai).isEqualTo(1);
        }
    }

    @Test
    void desPaiementsSansReponseNeBloquentPasLeRapprochementDesAutres() {
        // Point 9 de la revue : 150 paiements anciens sans réponse, puis un paiement confirmé.
        String bloque = "677999999";
        PrestataireDeTest.EN_ATTENTE.add(bloque);
        for (int i = 0; i < 150; i++) {
            base.sql("""
                            INSERT INTO vente_paiement (id, commande_id, acheteur_id, operateur, numero, montant, devise,
                                etat, cle_idempotence, session_id, debit_demande_le, cree_le)
                            VALUES (:id, :c, 'bloque', 'MTN', :n, 1000, 'XAF', 'INCONNU', :cle, :s, now(),
                                now() - interval '2 hours')
                            """)
                    .bind("id", UUID.randomUUID()).bind("c", UUID.randomUUID()).bind("n", bloque)
                    .bind("cle", "bloque-" + UUID.randomUUID()).bind("s", "bloque-" + i).then().block();
        }
        PrestataireDeTest.EN_ATTENTE.add(NUMERO_OK);
        String commandeId = commande(awa, a);
        String paiementId = paiement(awa, commandeId, NUMERO_OK);
        base.sql("UPDATE vente_paiement SET cree_le = now() - interval '30 minutes' WHERE id = :id")
                .bind("id", UUID.fromString(paiementId)).then().block();
        PrestataireDeTest.EN_ATTENTE.remove(NUMERO_OK);

        try {
            traitements.rapprocher().block();
            traitements.rapprocher().block();

            client.get().uri("/api/vente/commandes/{id}", commandeId)
                    .headers(h -> h.setBearerAuth(jeton(awa)))
                    .exchange().expectStatus().isOk()
                    .expectBody().jsonPath("$.etat").isEqualTo("PAYEE");
        } finally {
            base.sql("DELETE FROM vente_paiement WHERE acheteur_id = 'bloque'").then().block();
        }
    }

    @Test
    void unDebitIncoherentPasseEnAnomalieVisibleDeLAdministrateur() {
        String commandeId = commande(awa, a);
        String paiementId = paiement(awa, commandeId, NUMERO_INCOHERENT);

        verifier(awa, paiementId).jsonPath("$.etat").isEqualTo("ANOMALIE").jsonPath("$.etatCommande")
                .isEqualTo("EN_ATTENTE");
        assertThat(compter("SELECT count(*) AS n FROM socle_evenement_sortant WHERE cle_idempotence = :v",
                "paiement-confirme:" + paiementId)).isZero();

        client.get().uri("/api/vente/admin/paiements-en-anomalie?taille=100")
                .headers(h -> h.setBearerAuth(jeton(ADMIN)))
                .exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.elements[?(@.id == '" + paiementId + "')]").exists();
        client.get().uri("/api/vente/admin/paiements-en-anomalie")
                .headers(h -> h.setBearerAuth(jeton(awa)))
                .exchange().expectStatus().isForbidden();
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
