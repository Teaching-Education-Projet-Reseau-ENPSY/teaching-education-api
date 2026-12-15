package com.yowyob.teachingeducation.shared.evenement;

import io.r2dbc.spi.Readable;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import tools.jackson.databind.json.JsonMapper;

/**
 * Livre les événements de la boîte d'envoi aux abonnés.
 *
 * <ol>
 * <li>Réserve un lot d'événements dus ({@code FOR UPDATE SKIP LOCKED} : deux instances de l'API ne
 * prennent jamais le même).</li>
 * <li>Pour chaque abonné concerné, dans UNE transaction : écrit l'accusé (boîte de réception, clé
 * primaire événement + abonné) puis appelle l'abonné. Si l'accusé existe déjà, l'abonné n'est pas
 * rappelé : un événement livré deux fois n'a qu'un effet.</li>
 * <li>Tous les abonnés ont réussi : l'événement passe à TRAITE. Sinon : nouvel essai avec un délai
 * croissant, puis ECHEC.</li>
 * </ol>
 */
@Component
public class RelaisEvenements implements SupervisionEvenements {

    private static final Logger JOURNAL = LoggerFactory.getLogger(RelaisEvenements.class);
    private static final Duration DELAI_MAX = Duration.ofHours(1);

    private static final String RESERVATION = """
            UPDATE socle_evenement_sortant SET verrouille_jusqua = :jusqua
            WHERE id IN (
                SELECT id FROM socle_evenement_sortant
                WHERE etat = 'EN_ATTENTE' AND prochaine_tentative <= :maintenant
                  AND (verrouille_jusqua IS NULL OR verrouille_jusqua < :maintenant)
                ORDER BY cree_le
                LIMIT :lot
                FOR UPDATE SKIP LOCKED)
            RETURNING id, type, cle_idempotence, institution_id, charge::text AS charge, tentatives, cree_le
            """;

    private static final String ACCUSE = """
            INSERT INTO socle_evenement_traite (evenement_id, abonne, traite_le)
            VALUES (:evenement, :abonne, :maintenant)
            ON CONFLICT (evenement_id, abonne) DO NOTHING
            """;

    private final DatabaseClient base;
    private final TransactionalOperator transaction;
    private final List<AbonneEvenement> abonnes;
    private final JsonMapper json;
    private final EvenementsProperties proprietes;

    RelaisEvenements(DatabaseClient base, TransactionalOperator transaction, List<AbonneEvenement> abonnes,
            JsonMapper json, EvenementsProperties proprietes) {
        this.base = base;
        this.transaction = transaction;
        this.abonnes = List.copyOf(abonnes);
        this.json = json;
        this.proprietes = proprietes;
        verifierNomsUniques();
    }

    /** Un passage du relais. Renvoie le nombre d'événements traités entièrement. */
    public Mono<Long> relayer() {
        Instant maintenant = Instant.now();
        return base.sql(RESERVATION)
                .bind("jusqua", maintenant.plus(proprietes.verrou()))
                .bind("maintenant", maintenant)
                .bind("lot", proprietes.lot())
                .map(this::lire)
                .all()
                .sort((a, b) -> a.evenement().creeLe().compareTo(b.evenement().creeLe()))
                .concatMap(this::livrer)
                .filter(Boolean::booleanValue)
                .count();
    }

    private Mono<Boolean> livrer(Reserve reserve) {
        EvenementRecu evenement = reserve.evenement();
        List<AbonneEvenement> concernes = abonnes.stream()
                .filter(a -> a.types().contains(evenement.type()))
                .toList();
        if (concernes.isEmpty()) {
            JOURNAL.debug("Événement {} ({}) sans abonné.", evenement.id(), evenement.type());
        }
        List<String> erreurs = new ArrayList<>();
        return Flux.fromIterable(concernes)
                .concatMap(abonne -> livrerA(abonne, evenement)
                        .onErrorResume(e -> {
                            JOURNAL.warn("Abonné {} en échec sur l'événement {} ({}) : {}", abonne.nom(),
                                    evenement.id(), evenement.type(), e.toString());
                            erreurs.add(abonne.nom() + " : " + e);
                            return Mono.empty();
                        }))
                .then(Mono.defer(() -> erreurs.isEmpty()
                        ? marquerTraite(evenement.id()).thenReturn(true)
                        : marquerEchec(evenement.id(), reserve.tentatives(), String.join(" | ", erreurs))
                                .thenReturn(false)));
    }

    private Mono<Void> livrerA(AbonneEvenement abonne, EvenementRecu evenement) {
        Mono<Void> unite = base.sql(ACCUSE)
                .bind("evenement", evenement.id())
                .bind("abonne", abonne.nom())
                .bind("maintenant", Instant.now())
                .fetch().rowsUpdated()
                .flatMap(n -> n > 0 ? Mono.defer(() -> abonne.traiter(evenement)) : Mono.empty());
        return transaction.transactional(unite);
    }

    private Mono<Void> marquerTraite(UUID id) {
        return base.sql("""
                UPDATE socle_evenement_sortant
                SET etat = 'TRAITE', traite_le = :maintenant, verrouille_jusqua = NULL, derniere_erreur = NULL
                WHERE id = :id
                """)
                .bind("maintenant", Instant.now())
                .bind("id", id)
                .then();
    }

    private Mono<Void> marquerEchec(UUID id, int tentativesAvant, String erreur) {
        int tentatives = tentativesAvant + 1;
        boolean definitif = tentatives >= proprietes.tentativesMax();
        Instant prochaine = Instant.now().plus(delai(tentatives));
        if (definitif) {
            JOURNAL.error("Événement {} en ÉCHEC après {} tentatives.", id, tentatives);
        }
        return base.sql("""
                UPDATE socle_evenement_sortant
                SET etat = :etat, tentatives = :tentatives, prochaine_tentative = :prochaine,
                    verrouille_jusqua = NULL, derniere_erreur = :erreur
                WHERE id = :id
                """)
                .bind("etat", definitif ? "ECHEC" : "EN_ATTENTE")
                .bind("tentatives", tentatives)
                .bind("prochaine", prochaine)
                .bind("erreur", erreur.length() > 2000 ? erreur.substring(0, 2000) : erreur)
                .bind("id", id)
                .then();
    }

    /** 5 s, 10 s, 20 s… plafonné à une heure. */
    static Duration delai(int tentatives) {
        long secondes = 5L << Math.min(tentatives - 1, 20);
        Duration d = Duration.ofSeconds(secondes);
        return d.compareTo(DELAI_MAX) > 0 ? DELAI_MAX : d;
    }

    private Reserve lire(Readable ligne) {
        OffsetDateTime cree = ligne.get("cree_le", OffsetDateTime.class);
        EvenementRecu evenement = new EvenementRecu(
                ligne.get("id", UUID.class),
                ligne.get("type", String.class),
                ligne.get("cle_idempotence", String.class),
                ligne.get("institution_id", UUID.class),
                ligne.get("charge", String.class),
                cree == null ? null : cree.toInstant(),
                json);
        Integer tentatives = ligne.get("tentatives", Integer.class);
        return new Reserve(evenement, tentatives == null ? 0 : tentatives);
    }

    private void verifierNomsUniques() {
        List<String> noms = abonnes.stream().map(AbonneEvenement::nom).toList();
        if (noms.stream().distinct().count() != noms.size()) {
            throw new IllegalStateException("Deux abonnés aux événements portent le même nom : " + noms);
        }
        if (noms.stream().anyMatch(n -> n == null || n.isBlank() || n.length() > 100)) {
            throw new IllegalStateException("Nom d'abonné vide ou trop long (100 caractères au plus) : " + noms);
        }
    }

    // --- Supervision -------------------------------------------------------------------------

    @Override
    public Mono<Long> compterEnAttente() {
        return base.sql("SELECT count(*) AS n FROM socle_evenement_sortant WHERE etat = 'EN_ATTENTE'")
                .map(l -> l.get("n", Long.class))
                .one();
    }

    @Override
    public Flux<EvenementEnEchec> enEchec(int limite) {
        return base.sql("""
                SELECT id, type, cle_idempotence, tentatives, derniere_erreur FROM socle_evenement_sortant
                WHERE etat = 'ECHEC' ORDER BY cree_le DESC LIMIT :limite
                """)
                .bind("limite", Math.max(1, Math.min(limite, 200)))
                .map(l -> new EvenementEnEchec(l.get("id", UUID.class), l.get("type", String.class),
                        l.get("cle_idempotence", String.class), l.get("tentatives", Integer.class),
                        l.get("derniere_erreur", String.class)))
                .all();
    }

    @Override
    public Mono<Boolean> relancer(UUID evenementId) {
        return base.sql("""
                UPDATE socle_evenement_sortant
                SET etat = 'EN_ATTENTE', tentatives = 0, prochaine_tentative = :maintenant, verrouille_jusqua = NULL
                WHERE id = :id AND etat = 'ECHEC'
                """)
                .bind("maintenant", Instant.now())
                .bind("id", evenementId)
                .fetch().rowsUpdated()
                .map(n -> n > 0);
    }

    private record Reserve(EvenementRecu evenement, int tentatives) {
    }
}
