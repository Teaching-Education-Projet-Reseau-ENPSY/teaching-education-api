package com.yowyob.teachingeducation.catalogue.adapter.out.persistence;

import com.yowyob.teachingeducation.catalogue.application.port.out.ReconnaissanceRepositoryPort;
import com.yowyob.teachingeducation.catalogue.domain.Reconnaissance;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import io.r2dbc.spi.Readable;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Tables {@code catalogue_reconnaissance} et {@code catalogue_justificatif} (cours publics, sans
 * institution). Le service contrôle le cours ou le rôle de plateforme avant toute lecture.
 */
@Repository
class ReconnaissanceRepositoryAdapter implements ReconnaissanceRepositoryPort {

    private static final String CHAMPS = "SELECT r.*, (SELECT array_agg(j.fichier_id ORDER BY j.ordre) "
            + "FROM catalogue_justificatif j WHERE j.reconnaissance_id = r.id) AS justificatifs "
            + "FROM catalogue_reconnaissance r ";

    private final DatabaseClient base;

    ReconnaissanceRepositoryAdapter(DatabaseClient base) {
        this.base = base;
    }

    @Override
    public Mono<Reconnaissance> inserer(Reconnaissance r) {
        Mono<Void> demande = base.sql("INSERT INTO catalogue_reconnaissance (id, cours_id, auteur_id, etat, deposee_le, "
                        + "revision) VALUES (:id, :c, :a, :e, :d, 1)")
                .bind("id", r.id()).bind("c", r.coursId()).bind("a", r.auteurId()).bind("e", r.etat().name())
                .bind("d", r.deposeeLe()).then();
        Flux<Void> pieces = Flux.range(0, r.justificatifs().size())
                .concatMap(i -> base.sql("INSERT INTO catalogue_justificatif (reconnaissance_id, fichier_id, ordre) "
                                + "VALUES (:r, :f, :o)")
                        .bind("r", r.id()).bind("f", r.justificatifs().get(i)).bind("o", i + 1).then());
        return demande.thenMany(pieces).then(Mono.fromSupplier(() -> avecRevision(r, 1)));
    }

    @Override
    public Mono<Reconnaissance> trouver(UUID demandeId) {
        return base.sql(CHAMPS + "WHERE r.id = :id").bind("id", demandeId).map((row, meta) -> lire(row)).one();
    }

    @Override
    public Mono<Reconnaissance> enregistrerDecision(Reconnaissance r) {
        return Parametres.de().avec("id", r.id()).avec("e", r.etat().name()).avec("m", r.motif(), String.class)
                .avec("dl", r.decideeLe(), Instant.class).avec("dp", r.decideurId(), String.class)
                .avec("rev", r.revision())
                .lier(base.sql("UPDATE catalogue_reconnaissance SET etat = :e, motif = :m, decidee_le = :dl, "
                        + "decideur_id = :dp, revision = revision + 1 WHERE id = :id AND revision = :rev"))
                .fetch().rowsUpdated().flatMap(n -> n == 0
                        ? Mono.error(new OptimisticLockingFailureException("Demande décidée entre-temps."))
                        : Mono.just(avecRevision(r, r.revision() + 1)));
    }

    @Override
    public Flux<Reconnaissance> duCours(UUID coursId, PageDemandee page) {
        return base.sql(CHAMPS + "WHERE r.cours_id = :c ORDER BY r.deposee_le DESC, r.id LIMIT :l OFFSET :o")
                .bind("c", coursId).bind("l", page.taille()).bind("o", page.decalage())
                .map((row, meta) -> lire(row)).all();
    }

    @Override
    public Mono<Long> compterDuCours(UUID coursId) {
        return base.sql("SELECT count(*) AS n FROM catalogue_reconnaissance WHERE cours_id = :c").bind("c", coursId)
                .map((row, meta) -> row.get("n", Long.class)).one();
    }

    @Override
    public Flux<Reconnaissance> parEtat(Reconnaissance.Etat etat, PageDemandee page) {
        return base.sql(CHAMPS + "WHERE r.etat = :e ORDER BY r.deposee_le, r.id LIMIT :l OFFSET :o")
                .bind("e", etat.name()).bind("l", page.taille()).bind("o", page.decalage())
                .map((row, meta) -> lire(row)).all();
    }

    @Override
    public Mono<Long> compterParEtat(Reconnaissance.Etat etat) {
        return base.sql("SELECT count(*) AS n FROM catalogue_reconnaissance WHERE etat = :e").bind("e", etat.name())
                .map((row, meta) -> row.get("n", Long.class)).one();
    }

    private static Reconnaissance lire(Readable row) {
        UUID[] pieces = row.get("justificatifs", UUID[].class);
        return new Reconnaissance(row.get("id", UUID.class), row.get("cours_id", UUID.class),
                row.get("auteur_id", String.class), Reconnaissance.Etat.valueOf(row.get("etat", String.class)),
                row.get("motif", String.class), row.get("deposee_le", Instant.class),
                row.get("decidee_le", Instant.class), row.get("decideur_id", String.class),
                pieces == null ? List.of() : List.of(pieces), row.get("revision", Long.class));
    }

    private static Reconnaissance avecRevision(Reconnaissance r, long revision) {
        return new Reconnaissance(r.id(), r.coursId(), r.auteurId(), r.etat(), r.motif(), r.deposeeLe(), r.decideeLe(),
                r.decideurId(), r.justificatifs(), revision);
    }
}
