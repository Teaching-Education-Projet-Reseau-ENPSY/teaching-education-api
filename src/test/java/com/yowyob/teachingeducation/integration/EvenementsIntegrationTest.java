package com.yowyob.teachingeducation.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.yowyob.teachingeducation.shared.evenement.AbonneEvenement;
import com.yowyob.teachingeducation.shared.evenement.EvenementAPublier;
import com.yowyob.teachingeducation.shared.evenement.EvenementRecu;
import com.yowyob.teachingeducation.shared.evenement.PublicationEvenements;
import com.yowyob.teachingeducation.shared.evenement.RelaisEvenements;
import java.math.BigDecimal;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.reactive.TransactionalOperator;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import reactor.core.publisher.Mono;

/**
 * Événements entre modules sur une vraie base : publication dans la transaction, livraison unique
 * par abonné, nouvel essai après échec, échec définitif. Exigence du jalon : « une confirmation
 * rejouée ne crée pas de second droit ».
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {
    "teaching.evenements.relais-actif=false",
    "teaching.evenements.tentatives-max=3",
    "spring.task.scheduling.enabled=false"
})
class EvenementsIntegrationTest {

    static final String PAIEMENT = "test.paiement.confirme";
    static final String FRAGILE = "test.effet.fragile";
    static final String TOUJOURS_KO = "test.effet.impossible";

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

    /** Charge d'exemple, comme la publierait M7. */
    record PaiementConfirme(UUID paiementId, String acheteurId, BigDecimal montant) {
    }

    /** Appels reçus par clé d'idempotence et par abonné. */
    static final Map<String, AtomicInteger> APPELS = new ConcurrentHashMap<>();
    static final Map<String, AtomicInteger> ECHECS_A_PROVOQUER = new ConcurrentHashMap<>();

    static int appels(String abonne, String cle) {
        return APPELS.getOrDefault(abonne + "|" + cle, new AtomicInteger()).get();
    }

    @TestConfiguration
    static class Abonnes {

        /** Comme M8 : crée « un droit » (une ligne) par paiement confirmé. */
        @Bean
        AbonneEvenement droitsApresPaiement(DatabaseClient base) {
            return abonne("test.droits", Set.of(PAIEMENT), e -> {
                PaiementConfirme p = e.charge(PaiementConfirme.class);
                return base.sql("INSERT INTO test_droit (paiement_id, acheteur_id) VALUES (:p, :a)")
                        .bind("p", p.paiementId()).bind("a", p.acheteurId()).then();
            });
        }

        /** Second abonné au même événement (comme le registre des revenus). */
        @Bean
        AbonneEvenement registre() {
            return abonne("test.registre", Set.of(PAIEMENT, FRAGILE), e -> Mono.empty());
        }

        /** Écrit puis échoue tant qu'on le lui demande : l'écriture doit être annulée. */
        @Bean
        AbonneEvenement fragile(DatabaseClient base) {
            return abonne("test.fragile", Set.of(FRAGILE), e -> base.sql("INSERT INTO test_effet (cle) VALUES (:c)")
                    .bind("c", e.cleIdempotence()).then()
                    .then(Mono.defer(() -> {
                        AtomicInteger reste = ECHECS_A_PROVOQUER.get(e.cleIdempotence());
                        return reste != null && reste.getAndDecrement() > 0
                                ? Mono.error(new IllegalStateException("panne simulée"))
                                : Mono.empty();
                    })));
        }

        @Bean
        AbonneEvenement impossible() {
            return abonne("test.impossible", Set.of(TOUJOURS_KO),
                    e -> Mono.error(new IllegalStateException("toujours en panne")));
        }

        private static AbonneEvenement abonne(String nom, Set<String> types,
                java.util.function.Function<EvenementRecu, Mono<Void>> action) {
            return new AbonneEvenement() {
                @Override
                public String nom() {
                    return nom;
                }

                @Override
                public Set<String> types() {
                    return types;
                }

                @Override
                public Mono<Void> traiter(EvenementRecu evenement) {
                    APPELS.computeIfAbsent(nom + "|" + evenement.cleIdempotence(), k -> new AtomicInteger())
                            .incrementAndGet();
                    return action.apply(evenement);
                }
            };
        }
    }

    @Autowired
    PublicationEvenements publication;

    @Autowired
    RelaisEvenements relais;

    @Autowired
    DatabaseClient base;

    @Autowired
    TransactionalOperator transaction;

    @BeforeEach
    void tables() {
        base.sql("CREATE TABLE IF NOT EXISTS test_droit (paiement_id uuid PRIMARY KEY, acheteur_id text)")
                .then().block();
        base.sql("CREATE TABLE IF NOT EXISTS test_effet (cle text PRIMARY KEY)").then().block();
    }

    @Test
    void uneConfirmationRejoueeNeCreeQuUnSeulDroit() {
        UUID paiement = UUID.randomUUID();
        String cle = "paiement-confirme:" + paiement;
        PaiementConfirme charge = new PaiementConfirme(paiement, "acheteur-1", new BigDecimal("4500"));

        // Le prestataire renvoie cinq fois la même confirmation.
        for (int i = 0; i < 5; i++) {
            Boolean nouveau = publication.publier(EvenementAPublier.de(PAIEMENT, cle, null, charge)).block();
            assertThat(nouveau).isEqualTo(i == 0);
        }
        relais.relayer().block();
        relais.relayer().block();

        assertThat(appels("test.droits", cle)).isEqualTo(1);
        assertThat(appels("test.registre", cle)).isEqualTo(1);
        assertThat(droits(paiement)).isEqualTo(1);
        assertThat(etat(cle)).isEqualTo("TRAITE");
    }

    @Test
    void unEvenementRelivreApresUnePanneNEstPasRetraite() {
        UUID paiement = UUID.randomUUID();
        String cle = "paiement-confirme:" + paiement;
        publication.publier(EvenementAPublier.de(PAIEMENT, cle, null,
                new PaiementConfirme(paiement, "acheteur-2", BigDecimal.TEN))).block();
        relais.relayer().block();

        // Panne simulée : l'événement a été traité mais l'instance s'est arrêtée avant de le marquer.
        base.sql("UPDATE socle_evenement_sortant SET etat = 'EN_ATTENTE' WHERE cle_idempotence = :c")
                .bind("c", cle).then().block();
        relais.relayer().block();

        assertThat(appels("test.droits", cle)).isEqualTo(1);
        assertThat(droits(paiement)).isEqualTo(1);
        assertThat(etat(cle)).isEqualTo("TRAITE");
    }

    @Test
    void unAbonneEnEchecEstRetenteSansRejouerLesAutresNiGarderSesEcritures() {
        String cle = "fragile:" + UUID.randomUUID();
        ECHECS_A_PROVOQUER.put(cle, new AtomicInteger(1));
        publication.publier(EvenementAPublier.de(FRAGILE, cle, UUID.randomUUID(), Map.of("x", 1))).block();

        relais.relayer().block();
        assertThat(etat(cle)).isEqualTo("EN_ATTENTE");
        assertThat(tentatives(cle)).isEqualTo(1);
        assertThat(effets(cle)).as("l'écriture de l'essai raté est annulée").isZero();

        rendreDu(cle);
        relais.relayer().block();

        assertThat(etat(cle)).isEqualTo("TRAITE");
        assertThat(effets(cle)).isEqualTo(1);
        assertThat(appels("test.fragile", cle)).isEqualTo(2);
        assertThat(appels("test.registre", cle)).as("l'abonné qui avait réussi n'est pas rappelé").isEqualTo(1);
    }

    @Test
    void unEvenementPublieDansUneTransactionAnnuleeNExistePas() {
        String cle = "annule:" + UUID.randomUUID();
        Mono<Void> changementRate = publication.publier(EvenementAPublier.de(PAIEMENT, cle, null,
                        new PaiementConfirme(UUID.randomUUID(), "acheteur-3", BigDecimal.ONE)))
                .then(Mono.error(new IllegalStateException("le changement d'état échoue")));

        transaction.transactional(changementRate).onErrorResume(e -> Mono.empty()).block();

        assertThat(etat(cle)).isNull();
    }

    @Test
    void apresTroisEchecsLEvenementPasseEnEchecPuisPeutEtreRelance() {
        String cle = "impossible:" + UUID.randomUUID();
        publication.publier(EvenementAPublier.de(TOUJOURS_KO, cle, null, Map.of("x", 1))).block();

        for (int i = 0; i < 3; i++) {
            rendreDu(cle);
            relais.relayer().block();
        }

        assertThat(etat(cle)).isEqualTo("ECHEC");
        assertThat(relais.enEchec(50).collectList().block())
                .anySatisfy(e -> {
                    assertThat(e.cleIdempotence()).isEqualTo(cle);
                    assertThat(e.derniereErreur()).contains("toujours en panne");
                });

        UUID id = base.sql("SELECT id FROM socle_evenement_sortant WHERE cle_idempotence = :c").bind("c", cle)
                .map(l -> l.get("id", UUID.class)).one().block();
        assertThat(relais.relancer(id).block()).isTrue();
        assertThat(etat(cle)).isEqualTo("EN_ATTENTE");
    }

    private void rendreDu(String cle) {
        base.sql("UPDATE socle_evenement_sortant SET prochaine_tentative = now() WHERE cle_idempotence = :c")
                .bind("c", cle).then().block();
    }

    private String etat(String cle) {
        return base.sql("SELECT etat FROM socle_evenement_sortant WHERE cle_idempotence = :c").bind("c", cle)
                .map(l -> l.get("etat", String.class)).one().block();
    }

    private int tentatives(String cle) {
        return base.sql("SELECT tentatives FROM socle_evenement_sortant WHERE cle_idempotence = :c").bind("c", cle)
                .map(l -> l.get("tentatives", Integer.class)).one().block();
    }

    private long droits(UUID paiement) {
        return base.sql("SELECT count(*) AS n FROM test_droit WHERE paiement_id = :p").bind("p", paiement)
                .map(l -> l.get("n", Long.class)).one().block();
    }

    private long effets(String cle) {
        return base.sql("SELECT count(*) AS n FROM test_effet WHERE cle = :c").bind("c", cle)
                .map(l -> l.get("n", Long.class)).one().block();
    }
}
