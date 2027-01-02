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
import com.yowyob.teachingeducation.vente.domain.DefiPaiement;
import com.yowyob.teachingeducation.vente.domain.Paiement;
import com.yowyob.teachingeducation.vente.domain.Sequestre;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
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
 * Module vente sur une vraie base (contrat docs/contrats/vente.yaml), Kernel de test au format du
 * séquestre : parcours d'achat complet, une seule tentative par commande sous concurrence réelle,
 * réponse perdue, plantage et rattrapage, doublon remboursé sous concurrence, expiration.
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
    static final String CODE_OK = "482913";
    static final String CODE_REFUSE = "000000";
    static final String CODE_REPONSE_PERDUE = "222222";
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
     * Kernel de test, prioritaire sur le simulé : séquestres par commande, appels comptés, mise en
     * séquestre ralentie (pour provoquer les courses), relecture en panne pour les commandes de
     * {@link #EN_PANNE}.
     */
    static final class KernelDeTest implements PrestatairePaiementPort {
        static final Map<UUID, Sequestre> SEQUESTRES = new ConcurrentHashMap<>();
        static final Map<String, UUID> COMMANDE_DE = new ConcurrentHashMap<>();
        static final Map<UUID, AtomicInteger> CREATIONS = new ConcurrentHashMap<>();
        static final Map<UUID, AtomicInteger> LIBERATIONS = new ConcurrentHashMap<>();
        static final Map<UUID, AtomicInteger> REMBOURSEMENTS = new ConcurrentHashMap<>();
        static final Set<UUID> EN_PANNE = ConcurrentHashMap.newKeySet();

        static int compte(Map<UUID, AtomicInteger> compteur, String commandeId) {
            AtomicInteger n = compteur.get(UUID.fromString(commandeId));
            return n == null ? 0 : n.get();
        }

        static Sequestre tenir(UUID commandeId, long montant) {
            return SEQUESTRES.computeIfAbsent(commandeId, c -> {
                Sequestre s = new Sequestre("esc-" + UUID.randomUUID(), Sequestre.Statut.TENU, montant);
                COMMANDE_DE.put(s.id(), c);
                return s;
            });
        }

        @Override
        public Mono<String> portefeuilleAcheteur(String jetonAcheteur) {
            return Mono.just("w-acheteur");
        }

        @Override
        public Mono<String> portefeuilleOrganisation(String organisationId) {
            return organisationId.startsWith("org-sans-") ? Mono.empty() : Mono.just("w-" + organisationId);
        }

        @Override
        public Mono<DefiPaiement> demanderCode(Paiement paiement, String jetonAcheteur) {
            return Mono.just(new DefiPaiement("defi-" + UUID.randomUUID(), 300L, null));
        }

        @Override
        public Mono<Sequestre> creerSequestre(Paiement p, String jetonDefi, String code, String jetonAcheteur) {
            return Mono.delay(Duration.ofMillis(300)).flatMap(t -> {
                CREATIONS.computeIfAbsent(p.commandeId(), k -> new AtomicInteger()).incrementAndGet();
                return switch (code) {
                    case CODE_REFUSE -> Mono.error(new EchecPrestataire(true, Paiement.CODE_REFUSE, "code", null));
                    case CODE_REPONSE_PERDUE -> {
                        tenir(p.commandeId(), p.montant());
                        yield Mono.error(new EchecPrestataire(false, null, "délai dépassé", null));
                    }
                    default -> Mono.just(tenir(p.commandeId(), p.montant()));
                };
            });
        }

        @Override
        public Mono<Sequestre> sequestreDe(UUID commandeId) {
            return EN_PANNE.contains(commandeId) ? Mono.error(new IllegalStateException("Kernel injoignable"))
                    : Mono.justOrEmpty(SEQUESTRES.get(commandeId));
        }

        @Override
        public Mono<Sequestre> sequestre(String id) {
            return Mono.justOrEmpty(COMMANDE_DE.get(id)).map(SEQUESTRES::get);
        }

        @Override
        public Mono<Sequestre> liberer(String id) {
            return changer(id, Sequestre.Statut.LIBERE, LIBERATIONS);
        }

        @Override
        public Mono<Sequestre> rembourser(String id, String motif) {
            return changer(id, Sequestre.Statut.REMBOURSE, REMBOURSEMENTS);
        }

        @Override
        public Mono<Sequestre> geler(String id, String motif) {
            return changer(id, Sequestre.Statut.GELE, new ConcurrentHashMap<>());
        }

        private static synchronized Mono<Sequestre> changer(String id, Sequestre.Statut cible,
                Map<UUID, AtomicInteger> compteur) {
            UUID commande = COMMANDE_DE.get(id);
            Sequestre s = commande == null ? null : SEQUESTRES.get(commande);
            if (s == null || s.statut() == Sequestre.Statut.LIBERE || s.statut() == Sequestre.Statut.REMBOURSE) {
                return Mono.error(new EchecPrestataire(true, null, "refusé (409)", null));
            }
            compteur.computeIfAbsent(commande, k -> new AtomicInteger()).incrementAndGet();
            Sequestre nouveau = new Sequestre(id, cible, s.montant());
            SEQUESTRES.put(commande, nouveau);
            return Mono.just(nouveau);
        }
    }

    @TestConfiguration
    static class Doubles {
        @Bean
        @Primary
        PrestatairePaiementPort kernelDeTest() {
            return new KernelDeTest();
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
        fixerOffre(vendeur, cours).expectStatus().isOk()
                .expectBody().jsonPath("$.enVente").isEqualTo(true).jsonPath("$.version").isEqualTo(1);
    }

    // ------------------------------------------------------------------ outils

    private WebTestClient.ResponseSpec fixerOffre(String qui, UUID coursId) {
        return client.put().uri("/api/vente/cours/{c}/offre", coursId)
                .headers(h -> h.setBearerAuth(jeton(qui)))
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("prixComplet", 12_000, "unites", List.of(
                        Map.of("uniteId", a, "prixBase", 8_000),
                        Map.of("uniteId", b, "prixBase", 4_000),
                        Map.of("uniteId", c, "prixBase", 4_000))))
                .exchange();
    }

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

    private WebTestClient.ResponseSpec demanderCode(String qui, String commandeId) {
        return client.post().uri("/api/vente/commandes/{id}/paiement/code", commandeId)
                .headers(h -> h.setBearerAuth(jeton(qui)))
                .exchange();
    }

    /** Demande le code et renvoie le challengeToken. */
    private String code(String qui, String commandeId) {
        return demanderCode(qui, commandeId).expectStatus().isOk()
                .expectBody(Map.class).returnResult().getResponseBody().get("challengeToken").toString();
    }

    private WebTestClient.ResponseSpec payer(String qui, String commandeId, String defi, String code) {
        return client.post().uri("/api/vente/commandes/{id}/paiement", commandeId)
                .headers(h -> h.setBearerAuth(jeton(qui)))
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("challengeToken", defi, "code", code))
                .exchange();
    }

    private WebTestClient.BodyContentSpec payerAvecCode(String qui, String commandeId, String code) {
        return payer(qui, commandeId, code(qui, commandeId), code).expectStatus().isOk().expectBody();
    }

    private WebTestClient.BodyContentSpec lireCommande(String qui, String commandeId) {
        return client.get().uri("/api/vente/commandes/{id}", commandeId)
                .headers(h -> h.setBearerAuth(jeton(qui)))
                .exchange().expectStatus().isOk().expectBody();
    }

    private long compter(String sql, Object valeur) {
        return base.sql(sql).bind("v", valeur).map(l -> l.get("n", Long.class)).one().block();
    }

    private String etatPaiement(String commandeId) {
        return base.sql("SELECT etat FROM vente_paiement_sequestre WHERE commande_id = :c")
                .bind("c", UUID.fromString(commandeId)).map(l -> l.get("etat", String.class)).one().block();
    }

    private String idPaiement(String commandeId) {
        return base.sql("SELECT id FROM vente_paiement_sequestre WHERE commande_id = :c")
                .bind("c", UUID.fromString(commandeId)).map(l -> l.get("id", UUID.class).toString()).one().block();
    }

    private long evenements(String cle) {
        return compter("SELECT count(*) AS n FROM socle_evenement_sortant WHERE cle_idempotence = :v", cle);
    }

    /**
     * Plantage simulé : le code a été soumis et l'argent mis en séquestre, mais notre API est tombée
     * avant d'enregistrer le résultat (paiement EN_COURS depuis 10 minutes).
     */
    private void plantageApresMiseEnSequestre(String qui, String commandeId) {
        code(qui, commandeId);
        UUID id = UUID.fromString(commandeId);
        base.sql("UPDATE vente_commande SET etat = 'PAIEMENT_EN_COURS' WHERE id = :c").bind("c", id).then().block();
        base.sql("UPDATE vente_paiement_sequestre SET etat = 'EN_COURS', en_cours_depuis = now() - interval '10 minutes' "
                + "WHERE commande_id = :c").bind("c", id).then().block();
        long montant = base.sql("SELECT montant FROM vente_paiement_sequestre WHERE commande_id = :c").bind("c", id)
                .map(l -> l.get("montant", java.math.BigDecimal.class).longValueExact()).one().block();
        KernelDeTest.tenir(id, montant);
    }

    /** Seconde commande des mêmes unités, passée par un chemin imprévu : le filet doit la rattraper. */
    private String doublonDe(String qui, String commandeId) {
        UUID id = UUID.randomUUID();
        base.sql("""
                        INSERT INTO vente_commande (id, acheteur_id, devis_id, etat, lignes, montant_total, avoir_utilise,
                            cree_le, expire_le)
                        SELECT :id, acheteur_id, :devis, 'EN_ATTENTE', lignes, montant_total, 0, now(),
                            now() + interval '24 hours'
                        FROM vente_commande WHERE id = :origine
                        """)
                .bind("id", id).bind("devis", UUID.randomUUID()).bind("origine", UUID.fromString(commandeId))
                .then().block();
        return id.toString();
    }

    // ------------------------------------------------------------------ offre et vendeur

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
    void unVendeurSansPortefeuilleNeFixePasDePrix() {
        // L'organisation de sa session (org-sans-…) n'a pas de portefeuille : rien n'est retenu.
        String sansPortefeuille = "sans-" + UUID.randomUUID();
        UUID autre = UUID.randomUUID();
        catalogue.coursPublie(new CoursVendable(autre, sansPortefeuille, 1, true, Set.of(a, b, c))).block();

        fixerOffre(sansPortefeuille, autre).expectStatus().isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT)
                .expectBody().jsonPath("$.code").isEqualTo("VENDEUR_SANS_PORTEFEUILLE");
        assertThat(compter("SELECT count(*) AS n FROM vente_compte_vendeur WHERE vendeur_id = :v", sansPortefeuille))
                .isZero();
    }

    @Test
    void unCoursDInstitutionNEstPasVendableTantQueSonOrganisationNEstPasConnue() {
        UUID autre = UUID.randomUUID();
        String prof = "prof-" + UUID.randomUUID();
        catalogue.coursPublie(new CoursVendable(autre, prof, 1, true, Set.of(a, b, c), UUID.randomUUID())).block();

        fixerOffre(prof, autre).expectStatus().isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT)
                .expectBody().jsonPath("$.code").isEqualTo("VENDEUR_SANS_PORTEFEUILLE");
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

    // ------------------------------------------------------------------ parcours

    @Test
    void unAchatCompletDuDevisALaLiberation() {
        String devisId = devis(awa, a);
        String commandeId = commander(awa, devisId).expectStatus().isCreated()
                .expectBody(Map.class).returnResult().getResponseBody().get("id").toString();
        // Valider deux fois le même devis rend la même commande.
        commander(awa, devisId).expectStatus().isOk().expectBody().jsonPath("$.id").isEqualTo(commandeId);

        demanderCode(awa, commandeId).expectStatus().isOk().expectBody()
                .jsonPath("$.montant").isEqualTo(8_000)
                .jsonPath("$.challengeToken").exists();
        payerAvecCode(awa, commandeId, CODE_OK)
                .jsonPath("$.etat").isEqualTo("LIBERE")
                .jsonPath("$.etatCommande").isEqualTo("PAYEE")
                .jsonPath("$.sequestreId").exists();
        String paiementId = idPaiement(commandeId);

        assertThat(compter("SELECT (part_vendeur + part_plateforme)::bigint AS n FROM vente_paiement_sequestre WHERE id = :v",
                UUID.fromString(paiementId))).isEqualTo(8_000);
        assertThat(evenements("paiement-confirme:" + paiementId)).isEqualTo(1);
        assertThat(compter("SELECT count(*) AS n FROM socle_evenement_sortant WHERE type = 'vente.sequestre.libere' "
                + "AND charge::text LIKE '%' || :v || '%'", paiementId)).isEqualTo(1);
        assertThat(KernelDeTest.compte(KernelDeTest.CREATIONS, commandeId)).isEqualTo(1);
        assertThat(KernelDeTest.compte(KernelDeTest.LIBERATIONS, commandeId)).isEqualTo(1);
        assertThat(compter("SELECT count(*) AS n FROM vente_reservation WHERE commande_id = :v",
                UUID.fromString(commandeId))).isZero();
        assertThat(compter("SELECT count(*) AS n FROM vente_compte_vendeur WHERE vendeur_id = :v", vendeur))
                .isEqualTo(1);

        client.get().uri("/api/vente/commandes/{id}/facture", commandeId)
                .headers(h -> h.setBearerAuth(jeton(awa)))
                .exchange().expectStatus().isOk()
                .expectBody()
                .jsonPath("$.montantPaye").isEqualTo(8_000)
                .jsonPath("$.operateur").isEqualTo("PORTEFEUILLE")
                .jsonPath("$.numero").exists();

        // Le suivant bénéficie de la remise : le reste du cours ne coûte plus 8 000.
        client.post().uri("/api/vente/devis")
                .headers(h -> h.setBearerAuth(jeton(awa)))
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("articles", List.of(Map.of("coursId", cours, "coursComplet", true))))
                .exchange().expectStatus().isCreated()
                .expectBody().jsonPath("$.total").isEqualTo(4_000);
    }

    @Test
    void uneSeuleCommandeEnAttenteParCours() {
        String premier = devis(awa, a);
        String second = devis(awa, b);
        commander(awa, premier).expectStatus().isCreated();

        commander(awa, second).expectStatus().isEqualTo(HttpStatus.CONFLICT)
                .expectBody().jsonPath("$.code").isEqualTo("COMMANDE_EN_COURS");
        assertThat(compter("SELECT count(*) AS n FROM vente_commande WHERE devis_id = :v", UUID.fromString(second)))
                .isZero();
    }

    @Test
    void unCodeRefuseLaisseLaCommandePayable() {
        String commandeId = commande(awa, a);

        payer(awa, commandeId, code(awa, commandeId), CODE_REFUSE)
                .expectStatus().isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT)
                .expectBody().jsonPath("$.code").isEqualTo("CODE_REFUSE");

        lireCommande(awa, commandeId).jsonPath("$.etat").isEqualTo("EN_ATTENTE");
        assertThat(etatPaiement(commandeId)).isEqualTo("ABANDONNE");
        payerAvecCode(awa, commandeId, CODE_OK).jsonPath("$.etat").isEqualTo("LIBERE");
    }

    @Test
    void lesAchatsDUnAutreSontIntrouvables() {
        String commandeId = commande(awa, a);

        client.get().uri("/api/vente/commandes/{id}", commandeId)
                .headers(h -> h.setBearerAuth(jeton(bob)))
                .exchange().expectStatus().isNotFound();
        demanderCode(bob, commandeId).expectStatus().isNotFound();
    }

    @Test
    void uneCommandeNonPayeeExpireEtRendSesUnites() {
        String commandeId = commande(awa, a);
        base.sql("UPDATE vente_commande SET expire_le = :t WHERE id = :id")
                .bind("t", Instant.now().minusSeconds(60)).bind("id", UUID.fromString(commandeId)).then().block();

        traitements.expirerCommandes().block();

        lireCommande(awa, commandeId).jsonPath("$.etat").isEqualTo("EXPIREE");
        demanderCode(awa, commandeId).expectStatus().isEqualTo(HttpStatus.CONFLICT)
                .expectBody().jsonPath("$.code").isEqualTo("COMMANDE_NON_PAYABLE");
    }

    // ------------------------------------------------------------------ double paiement

    @Test
    void unDoubleClicNeSoumetQuUneTentative() {
        // Huit soumissions simultanées du même code pour la même commande.
        String commandeId = commande(awa, a);
        String defi = code(awa, commandeId);
        WebClient web = WebClient.create("http://localhost:" + port);
        String j = jeton(awa);

        List<Integer> statuts = Flux.range(0, 8)
                .flatMap(i -> web.post().uri("/api/vente/commandes/{id}/paiement", commandeId)
                        .headers(h -> h.setBearerAuth(j))
                        .contentType(MediaType.APPLICATION_JSON)
                        .bodyValue(Map.of("challengeToken", defi, "code", CODE_OK))
                        .exchangeToMono(r -> r.releaseBody().thenReturn(r.statusCode().value())), 8)
                .collectList().block(Duration.ofSeconds(30));

        assertThat(statuts).hasSize(8).allMatch(s -> s == 200 || s == 409);
        assertThat(statuts).filteredOn(s -> s == 200).hasSize(1);
        assertThat(KernelDeTest.compte(KernelDeTest.CREATIONS, commandeId)).isEqualTo(1);
        assertThat(evenements("paiement-confirme:" + idPaiement(commandeId))).isEqualTo(1);
    }

    @Test
    void uneReponsePerdueEstRelueEtJamaisRejouee() {
        String commandeId = commande(awa, a);

        payerAvecCode(awa, commandeId, CODE_REPONSE_PERDUE)
                .jsonPath("$.etat").isEqualTo("LIBERE")
                .jsonPath("$.etatCommande").isEqualTo("PAYEE");

        assertThat(KernelDeTest.compte(KernelDeTest.CREATIONS, commandeId)).isEqualTo(1);
    }

    @Test
    void unPlantageApresLaMiseEnSequestreEstRattrape() {
        String commandeId = commande(awa, a);
        plantageApresMiseEnSequestre(awa, commandeId);

        traitements.rattraper().block();
        traitements.rattraper().block();

        assertThat(etatPaiement(commandeId)).isEqualTo("LIBERE");
        lireCommande(awa, commandeId).jsonPath("$.etat").isEqualTo("PAYEE");
        assertThat(KernelDeTest.compte(KernelDeTest.LIBERATIONS, commandeId)).isEqualTo(1);
        assertThat(compter("SELECT count(*) AS n FROM socle_evenement_sortant WHERE type = 'vente.paiement.confirme' "
                + "AND charge::text LIKE '%' || :v || '%'", commandeId)).isEqualTo(1);
    }

    @Test
    void deuxSequestresDeLaMemeUniteNeSontJamaisLiberesTousLesDeux() {
        // Deux séquestres tenus pour la même unité, rattrapés par deux passages simultanés : verrou de
        // l'acheteur et transitions conditionnelles. Un est libéré, l'autre remboursé.
        for (int essai = 0; essai < 5; essai++) {
            String acheteur = "concurrent-" + UUID.randomUUID();
            String premiere = commande(acheteur, a);
            String seconde = doublonDe(acheteur, premiere);
            plantageApresMiseEnSequestre(acheteur, premiere);
            plantageApresMiseEnSequestre(acheteur, seconde);

            Flux.merge(Mono.fromCallable(() -> traitements.rattraper().block()).subscribeOn(Schedulers.boundedElastic()),
                            Mono.fromCallable(() -> traitements.rattraper().block()).subscribeOn(Schedulers.boundedElastic()))
                    .blockLast(Duration.ofSeconds(30));

            assertThat(compter("SELECT count(*) AS n FROM vente_paiement_sequestre WHERE acheteur_id = :v "
                    + "AND etat = 'LIBERE'", acheteur)).as("essai %d : libérés", essai).isEqualTo(1);
            assertThat(compter("SELECT count(*) AS n FROM vente_paiement_sequestre WHERE acheteur_id = :v "
                    + "AND etat = 'REMBOURSE'", acheteur)).as("essai %d : remboursés", essai).isEqualTo(1);
            assertThat(KernelDeTest.compte(KernelDeTest.LIBERATIONS, premiere)
                    + KernelDeTest.compte(KernelDeTest.LIBERATIONS, seconde)).as("essai %d", essai).isEqualTo(1);
            assertThat(compter("SELECT count(*) AS n FROM vente_commande WHERE acheteur_id = :v AND etat = 'REMBOURSEE'",
                    acheteur)).as("essai %d : commandes remboursées", essai).isEqualTo(1);
        }
    }

    @Test
    void unDoublonPayeParLeParcoursNormalEstRembourse() {
        String premiere = commande(awa, a);
        payerAvecCode(awa, premiere, CODE_OK).jsonPath("$.etat").isEqualTo("LIBERE");
        String seconde = doublonDe(awa, premiere);

        payerAvecCode(awa, seconde, CODE_OK)
                .jsonPath("$.etat").isEqualTo("REMBOURSE")
                .jsonPath("$.motif").isEqualTo("DOUBLON")
                .jsonPath("$.etatCommande").isEqualTo("REMBOURSEE");

        assertThat(KernelDeTest.compte(KernelDeTest.REMBOURSEMENTS, seconde)).isEqualTo(1);
        assertThat(compter("SELECT count(*) AS n FROM socle_evenement_sortant WHERE type = 'vente.paiement.rembourse' "
                + "AND charge::text LIKE '%' || :v || '%'", seconde)).isEqualTo(1);
    }

    @Test
    void desPaiementsSansReponseNeBloquentPasLeRattrapageDesAutres() {
        // 150 paiements anciens dont le Kernel ne répond pas, puis un séquestre tenu à rattraper.
        for (int i = 0; i < 150; i++) {
            UUID commande = UUID.randomUUID();
            KernelDeTest.EN_PANNE.add(commande);
            base.sql("""
                            INSERT INTO vente_paiement_sequestre (id, commande_id, acheteur_id, vendeur_id,
                                organisation_vendeur, montant, part_vendeur, part_plateforme, taux_commission, devise,
                                portefeuille_acheteur, portefeuille_vendeur, portefeuille_plateforme, etat, cree_le,
                                en_cours_depuis)
                            VALUES (:id, :c, 'bloque', 'v', 'org-v', 1000, 950, 50, 0.05, 'XAF', 'w-a', 'w-v', 'w-p', 'EN_COURS',
                                now() - interval '2 hours', now() - interval '2 hours')
                            """)
                    .bind("id", UUID.randomUUID()).bind("c", commande).then().block();
        }
        String commandeId = commande(awa, a);
        plantageApresMiseEnSequestre(awa, commandeId);

        try {
            traitements.rattraper().block();
            traitements.rattraper().block();

            lireCommande(awa, commandeId).jsonPath("$.etat").isEqualTo("PAYEE");
        } finally {
            base.sql("DELETE FROM vente_paiement_sequestre WHERE acheteur_id = 'bloque'").then().block();
        }
    }

    @Test
    void seulLAdministrateurVoitLesPaiementsParEtat() {
        String commandeId = commande(awa, a);
        payerAvecCode(awa, commandeId, CODE_OK);
        String paiementId = idPaiement(commandeId);

        client.get().uri("/api/vente/admin/paiements?etat=LIBERE&taille=100")
                .headers(h -> h.setBearerAuth(jeton(ADMIN)))
                .exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.elements[?(@.id == '" + paiementId + "')]").exists();
        client.get().uri("/api/vente/admin/paiements?etat=LIBERE")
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
                    .claim("organizationId", "org-" + utilisateur)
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
