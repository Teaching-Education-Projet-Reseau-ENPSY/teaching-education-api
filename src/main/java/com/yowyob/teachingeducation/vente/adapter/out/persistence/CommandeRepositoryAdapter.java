package com.yowyob.teachingeducation.vente.adapter.out.persistence;

import com.yowyob.teachingeducation.shared.web.Erreurs;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.vente.application.port.out.CommandeRepositoryPort;
import com.yowyob.teachingeducation.vente.domain.Commande;
import com.yowyob.teachingeducation.vente.domain.EtatCommande;
import com.yowyob.teachingeducation.vente.domain.LigneCommande;
import com.yowyob.teachingeducation.vente.domain.SituationAcheteur;
import io.r2dbc.spi.Readable;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import tools.jackson.databind.json.JsonMapper;

/**
 * Tables {@code vente_commande} (lignes en JSON) et {@code vente_reservation}. Les lectures d'API
 * filtrent sur l'acheteur. Les transitions d'état sont conditionnelles : {@code WHERE etat = :attendu}.
 */
@Repository
class CommandeRepositoryAdapter implements CommandeRepositoryPort {

    private static final String COLONNES = "id, acheteur_id, devis_id, etat, lignes::text AS lignes, "
            + "avoir_utilise, cree_le, expire_le, regle_le";

    private final DatabaseClient base;
    private final JsonMapper json;

    CommandeRepositoryAdapter(DatabaseClient base, JsonMapper json) {
        this.base = base;
        this.json = json;
    }

    @Override
    public Mono<Boolean> inserer(Commande c) {
        return Mono.fromCallable(() -> json.writeValueAsString(c.lignes()))
                .flatMap(lignes -> {
                    DatabaseClient.GenericExecuteSpec requete = base.sql("""
                                    INSERT INTO vente_commande (id, acheteur_id, devis_id, etat, lignes, montant_total,
                                        avoir_utilise, cree_le, expire_le, regle_le)
                                    VALUES (:id, :acheteur, :devis, :etat, CAST(:lignes AS jsonb), :total, :avoir,
                                        :cree, :expire, :regle)
                                    ON CONFLICT (devis_id) DO NOTHING
                                    """)
                            .bind("id", c.id())
                            .bind("acheteur", c.acheteurId())
                            .bind("devis", c.devisId())
                            .bind("etat", c.etat().name())
                            .bind("lignes", lignes)
                            .bind("total", Colonnes.montant(c.montantTotal()))
                            .bind("avoir", Colonnes.montant(c.avoirUtilise()))
                            .bind("cree", c.creeLe())
                            .bind("expire", c.expireLe());
                    return Colonnes.lier(requete, "regle", c.regleLe(), Instant.class).fetch().rowsUpdated();
                })
                .map(n -> n > 0);
    }

    @Override
    public Mono<Commande> trouver(UUID commandeId, String acheteurId) {
        return base.sql("SELECT " + COLONNES + " FROM vente_commande WHERE id = :id AND acheteur_id = :acheteur")
                .bind("id", commandeId)
                .bind("acheteur", acheteurId)
                .map(this::lire)
                .one();
    }

    @Override
    public Mono<Commande> trouver(UUID commandeId) {
        return base.sql("SELECT " + COLONNES + " FROM vente_commande WHERE id = :id")
                .bind("id", commandeId)
                .map(this::lire)
                .one();
    }

    @Override
    public Mono<Commande> parDevis(UUID devisId, String acheteurId) {
        return base.sql("SELECT " + COLONNES + " FROM vente_commande WHERE devis_id = :devis AND acheteur_id = :acheteur")
                .bind("devis", devisId)
                .bind("acheteur", acheteurId)
                .map(this::lire)
                .one();
    }

    @Override
    public Flux<Commande> page(String acheteurId, PageDemandee page) {
        return base.sql("SELECT " + COLONNES + " FROM vente_commande WHERE acheteur_id = :acheteur "
                        + "ORDER BY cree_le DESC, id LIMIT :taille OFFSET :decalage")
                .bind("acheteur", acheteurId)
                .bind("taille", page.taille())
                .bind("decalage", page.decalage())
                .map(this::lire)
                .all();
    }

    @Override
    public Mono<Long> compter(String acheteurId) {
        return base.sql("SELECT count(*) AS n FROM vente_commande WHERE acheteur_id = :acheteur")
                .bind("acheteur", acheteurId)
                .map(l -> l.get("n", Long.class))
                .one();
    }

    @Override
    public Mono<Boolean> changerEtat(Commande nouvelle, EtatCommande attendu) {
        DatabaseClient.GenericExecuteSpec requete = base.sql(
                        "UPDATE vente_commande SET etat = :etat, regle_le = :regle WHERE id = :id AND etat = :attendu")
                .bind("etat", nouvelle.etat().name())
                .bind("id", nouvelle.id())
                .bind("attendu", attendu.name());
        return Colonnes.lier(requete, "regle", nouvelle.regleLe(), Instant.class)
                .fetch().rowsUpdated()
                .map(n -> n > 0);
    }

    @Override
    public Flux<Commande> perimees(Instant maintenant, int lot) {
        return base.sql("SELECT " + COLONNES + " FROM vente_commande WHERE etat = 'EN_ATTENTE' "
                        + "AND expire_le <= :maintenant ORDER BY expire_le LIMIT :lot")
                .bind("maintenant", maintenant)
                .bind("lot", lot)
                .map(this::lire)
                .all();
    }

    @Override
    public Mono<SituationAcheteur> situation(String acheteurId, UUID coursId) {
        return payees(acheteurId)
                .flatMapIterable(Commande::lignes)
                .filter(l -> l.coursId().equals(coursId))
                .collectList()
                .map(lignes -> {
                    Set<UUID> detenues = new HashSet<>();
                    long paye = 0;
                    boolean complet = false;
                    for (LigneCommande l : lignes) {
                        detenues.addAll(l.uniteIds());
                        paye += l.montant();
                        complet |= l.coursComplet();
                    }
                    return new SituationAcheteur(acheteurId, coursId, detenues, paye, complet);
                });
    }

    private Flux<Commande> payees(String acheteurId) {
        return base.sql("SELECT " + COLONNES + " FROM vente_commande WHERE acheteur_id = :acheteur AND etat = 'PAYEE'")
                .bind("acheteur", acheteurId)
                .map(this::lire)
                .all();
    }

    @Override
    public Mono<Void> reserver(String acheteurId, Set<UUID> cours, UUID commandeId) {
        Instant maintenant = Instant.now();
        return Flux.fromIterable(cours)
                .concatMap(c -> base.sql("""
                                INSERT INTO vente_reservation (acheteur_id, cours_id, commande_id, reserve_le)
                                VALUES (:acheteur, :cours, :commande, :le)
                                ON CONFLICT DO NOTHING
                                """)
                        .bind("acheteur", acheteurId)
                        .bind("cours", c)
                        .bind("commande", commandeId)
                        .bind("le", maintenant)
                        .fetch().rowsUpdated())
                .reduce(0L, Long::sum)
                .flatMap(reservees -> reservees == cours.size()
                        ? Mono.<Void>empty()
                        : Mono.error(new Erreurs.Conflit("COMMANDE_EN_COURS",
                                "Vous avez déjà une commande en attente de paiement sur un cours de ce panier : "
                                        + "payez-la ou attendez son expiration.")));
    }

    @Override
    public Mono<Void> liberer(UUID commandeId) {
        return base.sql("DELETE FROM vente_reservation WHERE commande_id = :commande")
                .bind("commande", commandeId)
                .then();
    }

    @Override
    public Mono<Void> verrouiller(String acheteurId) {
        // pg_advisory_xact_lock renvoie void : converti en texte pour que le pilote lise la ligne.
        return base.sql("SELECT pg_advisory_xact_lock(hashtext(:cle))::text AS verrou")
                .bind("cle", "vente-acheteur:" + acheteurId)
                .map(l -> Boolean.TRUE)
                .all()
                .then();
    }

    @Override
    public Flux<Commande> achatsRetenus(String acheteurId, UUID commandeExclue) {
        return base.sql("SELECT c.id, c.acheteur_id, c.devis_id, c.etat, c.lignes::text AS lignes, c.avoir_utilise, "
                        + "c.cree_le, c.expire_le, c.regle_le FROM vente_commande c "
                        + "JOIN vente_paiement_sequestre p ON p.commande_id = c.id "
                        + "WHERE c.acheteur_id = :acheteur AND c.id <> :exclue "
                        + "AND p.etat IN ('LIBERATION', 'LIBERE')")
                .bind("acheteur", acheteurId)
                .bind("exclue", commandeExclue)
                .map(this::lire)
                .all();
    }

    private Commande lire(Readable l) {
        LigneCommande[] lignes = json.readValue(l.get("lignes", String.class), LigneCommande[].class);
        return new Commande(l.get("id", UUID.class), l.get("acheteur_id", String.class), l.get("devis_id", UUID.class),
                EtatCommande.valueOf(l.get("etat", String.class)), List.of(lignes),
                Colonnes.montant(l, "avoir_utilise"), Colonnes.instant(l, "cree_le"), Colonnes.instant(l, "expire_le"),
                Colonnes.instant(l, "regle_le"));
    }
}
