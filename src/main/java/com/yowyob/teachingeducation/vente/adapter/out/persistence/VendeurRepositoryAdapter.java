package com.yowyob.teachingeducation.vente.adapter.out.persistence;

import com.yowyob.teachingeducation.vente.application.port.out.VendeurRepositoryPort;
import com.yowyob.teachingeducation.vente.domain.CompteVendeur;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

/** Table {@code vente_compte_vendeur} : une ligne par vendeur, remplacée à chaque désignation. */
@Repository
class VendeurRepositoryAdapter implements VendeurRepositoryPort {

    private final DatabaseClient base;

    VendeurRepositoryAdapter(DatabaseClient base) {
        this.base = base;
    }

    @Override
    public Mono<CompteVendeur> trouver(String vendeurId) {
        return base.sql("SELECT vendeur_id, organisation_id, portefeuille_id, verifie_le FROM vente_compte_vendeur "
                        + "WHERE vendeur_id = :vendeur")
                .bind("vendeur", vendeurId)
                .map(l -> new CompteVendeur(l.get("vendeur_id", String.class), l.get("organisation_id", String.class),
                        l.get("portefeuille_id", String.class), Colonnes.instant(l, "verifie_le")))
                .one();
    }

    @Override
    public Mono<Void> enregistrer(CompteVendeur c) {
        return base.sql("""
                        INSERT INTO vente_compte_vendeur (vendeur_id, organisation_id, portefeuille_id, verifie_le)
                        VALUES (:vendeur, :organisation, :portefeuille, :le)
                        ON CONFLICT (vendeur_id) DO UPDATE SET organisation_id = EXCLUDED.organisation_id,
                            portefeuille_id = EXCLUDED.portefeuille_id, verifie_le = EXCLUDED.verifie_le
                        """)
                .bind("vendeur", c.vendeurId())
                .bind("organisation", c.organisationId())
                .bind("portefeuille", c.portefeuilleId())
                .bind("le", c.verifieLe())
                .then();
    }
}
