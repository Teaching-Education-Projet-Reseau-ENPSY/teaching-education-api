package com.yowyob.teachingeducation.vente.adapter.out.persistence;

import com.yowyob.teachingeducation.vente.application.port.out.FactureRepositoryPort;
import com.yowyob.teachingeducation.vente.domain.Facture;
import com.yowyob.teachingeducation.vente.domain.LigneCommande;
import com.yowyob.teachingeducation.vente.domain.Operateur;
import io.r2dbc.spi.Readable;
import java.util.List;
import java.util.UUID;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;
import tools.jackson.databind.json.JsonMapper;

/** Table {@code vente_facture} ; une facture par commande (contrainte {@code uk_vente_facture_commande}). */
@Repository
class FactureRepositoryAdapter implements FactureRepositoryPort {

    private final DatabaseClient base;
    private final JsonMapper json;

    FactureRepositoryAdapter(DatabaseClient base, JsonMapper json) {
        this.base = base;
        this.json = json;
    }

    @Override
    public Mono<Long> prochainNumero() {
        // Ligne unique verrouillée jusqu'à la fin de la transaction : annulée, elle rend son numéro.
        return base.sql("UPDATE vente_facture_compteur SET dernier = dernier + 1 WHERE id = 1 RETURNING dernier")
                .map(l -> l.get("dernier", Long.class))
                .one();
    }

    @Override
    public Mono<Boolean> inserer(Facture f) {
        return Mono.fromCallable(() -> json.writeValueAsString(f.lignes()))
                .flatMap(lignes -> base.sql("""
                                INSERT INTO vente_facture (id, numero, commande_id, acheteur_id, lignes, montant_total,
                                    avoir_utilise, montant_paye, operateur, emise_le)
                                VALUES (:id, :numero, :commande, :acheteur, CAST(:lignes AS jsonb), :total, :avoir,
                                    :paye, :operateur, :le)
                                ON CONFLICT (commande_id) DO NOTHING
                                """)
                        .bind("id", f.id())
                        .bind("numero", f.numero())
                        .bind("commande", f.commandeId())
                        .bind("acheteur", f.acheteurId())
                        .bind("lignes", lignes)
                        .bind("total", Colonnes.montant(f.montantTotal()))
                        .bind("avoir", Colonnes.montant(f.avoirUtilise()))
                        .bind("paye", Colonnes.montant(f.montantPaye()))
                        .bind("operateur", f.operateur().name())
                        .bind("le", f.emiseLe())
                        .fetch().rowsUpdated())
                .map(n -> n > 0);
    }

    @Override
    public Mono<Facture> parCommande(UUID commandeId, String acheteurId) {
        return base.sql("SELECT id, numero, commande_id, acheteur_id, lignes::text AS lignes, montant_total, "
                        + "avoir_utilise, montant_paye, operateur, emise_le FROM vente_facture "
                        + "WHERE commande_id = :commande AND acheteur_id = :acheteur")
                .bind("commande", commandeId)
                .bind("acheteur", acheteurId)
                .map(this::lire)
                .one();
    }

    private Facture lire(Readable l) {
        LigneCommande[] lignes = json.readValue(l.get("lignes", String.class), LigneCommande[].class);
        return new Facture(l.get("id", UUID.class), l.get("numero", String.class), l.get("commande_id", UUID.class),
                l.get("acheteur_id", String.class), List.of(lignes), Colonnes.montant(l, "montant_total"),
                Colonnes.montant(l, "avoir_utilise"), Colonnes.montant(l, "montant_paye"),
                Operateur.valueOf(l.get("operateur", String.class)), Colonnes.instant(l, "emise_le"));
    }
}
