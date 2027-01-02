package com.yowyob.teachingeducation.vente.adapter.out.persistence;

import com.yowyob.teachingeducation.vente.application.port.out.CatalogueVenteRepositoryPort;
import com.yowyob.teachingeducation.vente.domain.CoursVendable;
import com.yowyob.teachingeducation.vente.domain.ModeVente;
import com.yowyob.teachingeducation.vente.domain.OffreVendeur;
import com.yowyob.teachingeducation.vente.domain.UniteTarifee;
import io.r2dbc.spi.Readable;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

/**
 * Tables {@code vente_cours} (projection du catalogue, une ligne par cours) et {@code vente_offre}
 * (une ligne par version d'offre). Données publiques de la place de marché : hors institution.
 */
@Repository
class CatalogueVenteRepositoryAdapter implements CatalogueVenteRepositoryPort {

    private final DatabaseClient base;

    CatalogueVenteRepositoryAdapter(DatabaseClient base) {
        this.base = base;
    }

    @Override
    public Mono<CoursVendable> cours(UUID coursId) {
        return base.sql("SELECT cours_id, vendeur_id, version, publie, unites, institution_id FROM vente_cours "
                        + "WHERE cours_id = :c")
                .bind("c", coursId)
                .map(CatalogueVenteRepositoryAdapter::lireCours)
                .one();
    }

    /**
     * Un retrait enregistré pour une version au moins aussi récente l'emporte : un événement de
     * retrait reçu AVANT la publication n'est pas perdu.
     */
    @Override
    public Mono<Void> enregistrerCours(CoursVendable cours) {
        DatabaseClient.GenericExecuteSpec requete = base.sql("""
                        INSERT INTO vente_cours (cours_id, vendeur_id, version, publie, unites, institution_id, maj_le)
                        VALUES (:c, :vendeur, :version, :publie AND NOT EXISTS (
                                    SELECT 1 FROM vente_cours_retrait r WHERE r.cours_id = :c AND r.version >= :version),
                                :unites, :institution, :maintenant)
                        ON CONFLICT (cours_id) DO UPDATE
                        SET vendeur_id = EXCLUDED.vendeur_id, version = EXCLUDED.version, publie = EXCLUDED.publie,
                            unites = EXCLUDED.unites, institution_id = EXCLUDED.institution_id, maj_le = EXCLUDED.maj_le
                        WHERE vente_cours.version <= EXCLUDED.version
                        """)
                .bind("c", cours.coursId())
                .bind("vendeur", cours.vendeurId())
                .bind("version", cours.version())
                .bind("publie", cours.publie())
                .bind("unites", Colonnes.joindre(cours.unites()))
                .bind("maintenant", Instant.now());
        return Colonnes.lier(requete, "institution", cours.institutionId(), UUID.class).then();
    }

    @Override
    public Mono<Void> retirerCours(UUID coursId, int version) {
        Instant maintenant = Instant.now();
        Mono<Void> retrait = base.sql("""
                        INSERT INTO vente_cours_retrait (cours_id, version, retire_le) VALUES (:c, :version, :maintenant)
                        ON CONFLICT (cours_id) DO UPDATE
                        SET version = GREATEST(vente_cours_retrait.version, EXCLUDED.version), retire_le = EXCLUDED.retire_le
                        """)
                .bind("c", coursId)
                .bind("version", version)
                .bind("maintenant", maintenant)
                .then();
        Mono<Void> projection = base.sql("UPDATE vente_cours SET publie = false, maj_le = :maintenant "
                        + "WHERE cours_id = :c AND version <= :version")
                .bind("c", coursId)
                .bind("version", version)
                .bind("maintenant", maintenant)
                .then();
        return retrait.then(projection);
    }

    @Override
    public Mono<OffreVendeur> offre(UUID coursId) {
        return base.sql("SELECT cours_id, version, vendeur_id, prix_complet, unites, mode_vente, apercus, cree_le "
                        + "FROM vente_offre WHERE cours_id = :c ORDER BY version DESC LIMIT 1")
                .bind("c", coursId)
                .map(CatalogueVenteRepositoryAdapter::lireOffre)
                .one();
    }

    @Override
    public Mono<Boolean> ajouterOffre(OffreVendeur offre) {
        String unites = offre.unites().stream().map(u -> u.uniteId() + "=" + u.prixBase())
                .collect(Collectors.joining(","));
        return base.sql("""
                        INSERT INTO vente_offre (cours_id, version, vendeur_id, prix_complet, unites, mode_vente,
                            apercus, cree_le)
                        VALUES (:c, :version, :vendeur, :prix, :unites, :mode, :apercus, :le)
                        ON CONFLICT DO NOTHING
                        """)
                .bind("c", offre.coursId())
                .bind("version", offre.version())
                .bind("vendeur", offre.vendeurId())
                .bind("prix", Colonnes.montant(offre.prixComplet()))
                .bind("unites", unites)
                .bind("mode", offre.modeVente().name())
                .bind("apercus", Colonnes.joindre(offre.apercus()))
                .bind("le", offre.majLe())
                .fetch().rowsUpdated()
                .map(n -> n > 0);
    }

    private static CoursVendable lireCours(Readable l) {
        Integer version = l.get("version", Integer.class);
        Boolean publie = l.get("publie", Boolean.class);
        return new CoursVendable(l.get("cours_id", UUID.class), l.get("vendeur_id", String.class),
                version == null ? 0 : version, Boolean.TRUE.equals(publie),
                Colonnes.separer(l.get("unites", String.class)), l.get("institution_id", UUID.class));
    }

    private static OffreVendeur lireOffre(Readable l) {
        List<UniteTarifee> unites = new ArrayList<>();
        String texte = l.get("unites", String.class);
        if (texte != null && !texte.isBlank()) {
            for (String paire : texte.split(",")) {
                String[] p = paire.split("=");
                unites.add(new UniteTarifee(UUID.fromString(p[0].trim()), Long.parseLong(p[1].trim())));
            }
        }
        Integer version = l.get("version", Integer.class);
        return new OffreVendeur(l.get("cours_id", UUID.class), l.get("vendeur_id", String.class),
                version == null ? 1 : version, Colonnes.montant(l, "prix_complet"), unites,
                ModeVente.valueOf(l.get("mode_vente", String.class)), Colonnes.separer(l.get("apercus", String.class)),
                Colonnes.instant(l, "cree_le"));
    }
}
