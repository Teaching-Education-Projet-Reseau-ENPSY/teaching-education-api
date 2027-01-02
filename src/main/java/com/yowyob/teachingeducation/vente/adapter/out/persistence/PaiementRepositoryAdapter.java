package com.yowyob.teachingeducation.vente.adapter.out.persistence;

import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.vente.application.port.out.PaiementRepositoryPort;
import com.yowyob.teachingeducation.vente.domain.EtatPaiement;
import com.yowyob.teachingeducation.vente.domain.Paiement;
import com.yowyob.teachingeducation.vente.domain.PartsSequestre;
import io.r2dbc.spi.Readable;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Table {@code vente_paiement_sequestre} : un paiement par commande ({@code commande_id} unique). Les
 * transitions d'état sont conditionnelles ({@code WHERE etat IN (...)}) : deux voies concurrentes
 * (requête, tâche de rattrapage) n'ont d'effet qu'une fois.
 */
@Repository
class PaiementRepositoryAdapter implements PaiementRepositoryPort {

    private static final String TABLE = "vente_paiement_sequestre";
    private static final String COLONNES = "id, commande_id, acheteur_id, vendeur_id, organisation_vendeur, montant, "
            + "part_vendeur, part_plateforme, taux_commission, portefeuille_acheteur, portefeuille_vendeur, portefeuille_plateforme, "
            + "etat, sequestre_id, motif, cree_le, en_cours_depuis, tenu_le, libere_le, rembourse_le";

    private final DatabaseClient base;

    PaiementRepositoryAdapter(DatabaseClient base) {
        this.base = base;
    }

    @Override
    public Mono<Boolean> preparer(Paiement p) {
        DatabaseClient.GenericExecuteSpec requete = base.sql("INSERT INTO " + TABLE + " (" + COLONNES + ", devise) "
                        + """
                        VALUES (:id, :commande, :acheteur, :vendeur, :organisation, :montant, :part_vendeur,
                            :part_plateforme, :taux, :pf_acheteur, :pf_vendeur, :pf_plateforme, :etat, :sequestre, :motif,
                            :cree, :en_cours, :tenu, :libere, :rembourse, :devise)
                        ON CONFLICT (commande_id) DO UPDATE SET
                            organisation_vendeur = EXCLUDED.organisation_vendeur,
                            montant = EXCLUDED.montant,
                            part_vendeur = EXCLUDED.part_vendeur,
                            part_plateforme = EXCLUDED.part_plateforme,
                            taux_commission = EXCLUDED.taux_commission,
                            portefeuille_acheteur = EXCLUDED.portefeuille_acheteur,
                            portefeuille_vendeur = EXCLUDED.portefeuille_vendeur,
                            portefeuille_plateforme = EXCLUDED.portefeuille_plateforme,
                            etat = EXCLUDED.etat,
                            sequestre_id = NULL,
                            motif = NULL,
                            en_cours_depuis = NULL,
                            tenu_le = NULL,
                            libere_le = NULL,
                            rembourse_le = NULL,
                            verifie_le = NULL
                        WHERE vente_paiement_sequestre.etat IN ('PREPARE', 'ABANDONNE')
                            OR (vente_paiement_sequestre.etat = 'REMBOURSE' AND vente_paiement_sequestre.tenu_le IS NULL)
                        """)
                .bind("id", p.id())
                .bind("commande", p.commandeId())
                .bind("acheteur", p.acheteurId())
                .bind("vendeur", p.vendeurId())
                .bind("montant", Colonnes.montant(p.montant()))
                .bind("part_vendeur", Colonnes.montant(p.parts().partVendeur()))
                .bind("part_plateforme", Colonnes.montant(p.parts().partPlateforme()))
                .bind("taux", p.parts().taux())
                .bind("etat", p.etat().name())
                .bind("cree", p.creeLe())
                .bind("devise", p.devise());
        Paiement.Portefeuilles pf = p.portefeuilles();
        requete = Colonnes.lier(requete, "organisation", p.organisationVendeur(), String.class);
        requete = Colonnes.lier(requete, "pf_acheteur", pf == null ? null : pf.acheteur(), String.class);
        requete = Colonnes.lier(requete, "pf_vendeur", pf == null ? null : pf.vendeur(), String.class);
        requete = Colonnes.lier(requete, "pf_plateforme", pf == null ? null : pf.plateforme(), String.class);
        requete = dates(Colonnes.lier(requete, "sequestre", p.sequestreId(), String.class), p);
        requete = Colonnes.lier(requete, "motif", p.motif(), String.class);
        return requete.fetch().rowsUpdated().map(n -> n > 0);
    }

    @Override
    public Mono<Paiement> trouver(UUID paiementId, String acheteurId) {
        return base.sql("SELECT " + COLONNES + " FROM " + TABLE + " WHERE id = :id AND acheteur_id = :acheteur")
                .bind("id", paiementId)
                .bind("acheteur", acheteurId)
                .map(PaiementRepositoryAdapter::lire)
                .one();
    }

    @Override
    public Mono<Paiement> trouver(UUID paiementId) {
        return base.sql("SELECT " + COLONNES + " FROM " + TABLE + " WHERE id = :id")
                .bind("id", paiementId)
                .map(PaiementRepositoryAdapter::lire)
                .one();
    }

    @Override
    public Mono<Paiement> parCommande(UUID commandeId) {
        return base.sql("SELECT " + COLONNES + " FROM " + TABLE + " WHERE commande_id = :commande")
                .bind("commande", commandeId)
                .map(PaiementRepositoryAdapter::lire)
                .one();
    }

    @Override
    public Mono<Boolean> changerEtat(Paiement nouveau, Set<EtatPaiement> attendus) {
        List<String> etats = attendus.stream().map(Enum::name).toList();
        DatabaseClient.GenericExecuteSpec requete = base.sql("UPDATE " + TABLE + " SET etat = :etat, "
                        + "sequestre_id = :sequestre, motif = :motif, en_cours_depuis = :en_cours, tenu_le = :tenu, "
                        + "libere_le = :libere, rembourse_le = :rembourse WHERE id = :id AND etat IN (:attendus)")
                .bind("etat", nouveau.etat().name())
                .bind("id", nouveau.id())
                .bind("attendus", etats);
        requete = Colonnes.lier(requete, "sequestre", nouveau.sequestreId(), String.class);
        requete = Colonnes.lier(requete, "motif", nouveau.motif(), String.class);
        return dates(requete, nouveau).fetch().rowsUpdated().map(n -> n > 0);
    }

    @Override
    public Mono<Void> marquerVerifie(UUID paiementId, Instant le) {
        return base.sql("UPDATE " + TABLE + " SET verifie_le = :le WHERE id = :id")
                .bind("le", le)
                .bind("id", paiementId)
                .then();
    }

    @Override
    public Flux<Paiement> aRattraper(Instant soumisAvant, Instant decideAvant, int lot) {
        // Toutes les commandes, même expirées : un séquestre créé tard doit être relu et honoré.
        // Un séquestre refusé avant d'être tenu n'a pas de tenu_le : sa date de soumission compte.
        // Jamais vérifiés d'abord (verifie_le nul), puis les moins récemment vérifiés.
        return base.sql("SELECT " + COLONNES + " FROM " + TABLE + " WHERE "
                        + "(etat = 'EN_COURS' AND en_cours_depuis <= :soumis) "
                        + "OR (etat IN ('TENU', 'LIBERATION', 'REMBOURSEMENT') "
                        + "AND coalesce(tenu_le, en_cours_depuis, cree_le) <= :decide) "
                        + "ORDER BY verifie_le ASC NULLS FIRST, cree_le LIMIT :lot")
                .bind("soumis", soumisAvant)
                .bind("decide", decideAvant)
                .bind("lot", lot)
                .map(PaiementRepositoryAdapter::lire)
                .all();
    }

    @Override
    public Flux<Paiement> parEtat(EtatPaiement etat, PageDemandee page) {
        return base.sql("SELECT " + COLONNES + " FROM " + TABLE + " WHERE etat = :etat "
                        + "ORDER BY cree_le DESC, id LIMIT :taille OFFSET :decalage")
                .bind("etat", etat.name())
                .bind("taille", page.taille())
                .bind("decalage", page.decalage())
                .map(PaiementRepositoryAdapter::lire)
                .all();
    }

    @Override
    public Mono<Long> compterParEtat(EtatPaiement etat) {
        return base.sql("SELECT count(*) AS n FROM " + TABLE + " WHERE etat = :etat")
                .bind("etat", etat.name())
                .map(l -> l.get("n", Long.class))
                .one();
    }

    private static DatabaseClient.GenericExecuteSpec dates(DatabaseClient.GenericExecuteSpec requete, Paiement p) {
        requete = Colonnes.lier(requete, "en_cours", p.enCoursDepuis(), Instant.class);
        requete = Colonnes.lier(requete, "tenu", p.tenuLe(), Instant.class);
        requete = Colonnes.lier(requete, "libere", p.libereLe(), Instant.class);
        return Colonnes.lier(requete, "rembourse", p.rembourseLe(), Instant.class);
    }

    private static Paiement lire(Readable l) {
        String pfAcheteur = l.get("portefeuille_acheteur", String.class);
        Paiement.Portefeuilles portefeuilles = pfAcheteur == null ? null : new Paiement.Portefeuilles(pfAcheteur,
                l.get("portefeuille_vendeur", String.class), l.get("portefeuille_plateforme", String.class));
        return new Paiement(l.get("id", UUID.class), l.get("commande_id", UUID.class),
                l.get("acheteur_id", String.class), l.get("vendeur_id", String.class),
                l.get("organisation_vendeur", String.class),
                new PartsSequestre(Colonnes.montant(l, "montant"), Colonnes.montant(l, "part_vendeur"),
                        Colonnes.montant(l, "part_plateforme"), l.get("taux_commission", BigDecimal.class)),
                portefeuilles, EtatPaiement.valueOf(l.get("etat", String.class)), l.get("sequestre_id", String.class),
                l.get("motif", String.class), Colonnes.instant(l, "cree_le"), Colonnes.instant(l, "en_cours_depuis"),
                Colonnes.instant(l, "tenu_le"), Colonnes.instant(l, "libere_le"), Colonnes.instant(l, "rembourse_le"));
    }
}
