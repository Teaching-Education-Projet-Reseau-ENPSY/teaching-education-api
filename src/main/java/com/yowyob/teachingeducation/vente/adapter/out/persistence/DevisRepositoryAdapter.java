package com.yowyob.teachingeducation.vente.adapter.out.persistence;

import com.yowyob.teachingeducation.vente.application.port.out.DevisRepositoryPort;
import com.yowyob.teachingeducation.vente.domain.DevisAchat;
import com.yowyob.teachingeducation.vente.domain.LigneDevis;
import io.r2dbc.spi.Readable;
import java.util.List;
import java.util.UUID;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;
import tools.jackson.databind.json.JsonMapper;

/** Table {@code vente_devis} ; les lignes sont stockées en JSON. Chaque lecture filtre sur l'acheteur. */
@Repository
class DevisRepositoryAdapter implements DevisRepositoryPort {

    private final DatabaseClient base;
    private final JsonMapper json;

    DevisRepositoryAdapter(DatabaseClient base, JsonMapper json) {
        this.base = base;
        this.json = json;
    }

    @Override
    public Mono<DevisAchat> enregistrer(DevisAchat devis) {
        return Mono.fromCallable(() -> json.writeValueAsString(devis.lignes()))
                .flatMap(lignes -> base.sql("""
                                INSERT INTO vente_devis (id, acheteur_id, lignes, cree_le, expire_le)
                                VALUES (:id, :acheteur, CAST(:lignes AS jsonb), :cree, :expire)
                                """)
                        .bind("id", devis.id())
                        .bind("acheteur", devis.acheteurId())
                        .bind("lignes", lignes)
                        .bind("cree", devis.creeLe())
                        .bind("expire", devis.expireLe())
                        .then())
                .thenReturn(devis);
    }

    @Override
    public Mono<DevisAchat> trouver(UUID devisId, String acheteurId) {
        return base.sql("SELECT id, acheteur_id, lignes::text AS lignes, cree_le, expire_le FROM vente_devis "
                        + "WHERE id = :id AND acheteur_id = :acheteur")
                .bind("id", devisId)
                .bind("acheteur", acheteurId)
                .map(this::lire)
                .one();
    }

    @Override
    public Mono<Void> supprimerDe(String acheteurId) {
        return base.sql("DELETE FROM vente_devis WHERE acheteur_id = :acheteur").bind("acheteur", acheteurId).then();
    }

    private DevisAchat lire(Readable l) {
        LigneDevis[] lignes = json.readValue(l.get("lignes", String.class), LigneDevis[].class);
        return new DevisAchat(l.get("id", UUID.class), l.get("acheteur_id", String.class), List.of(lignes),
                Colonnes.instant(l, "cree_le"), Colonnes.instant(l, "expire_le"));
    }
}
