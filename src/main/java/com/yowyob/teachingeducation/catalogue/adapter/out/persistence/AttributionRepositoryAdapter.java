package com.yowyob.teachingeducation.catalogue.adapter.out.persistence;

import com.yowyob.teachingeducation.catalogue.application.port.out.AttributionsRepositoryPort;
import com.yowyob.teachingeducation.catalogue.domain.Attribution;
import io.r2dbc.spi.Readable;
import java.time.Instant;
import java.util.UUID;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Attributions aux co-formateurs : une seule active par cours et co-formateur (index unique partiel). */
@Component
class AttributionRepositoryAdapter implements AttributionsRepositoryPort {

    private static final String CHAMPS = "SELECT * FROM catalogue_attribution ";

    private final DatabaseClient base;

    AttributionRepositoryAdapter(DatabaseClient base) {
        this.base = base;
    }

    @Override
    public Mono<Attribution> inserer(Attribution a) {
        return Parametres.de().avec("id", a.id()).avec("c", a.coursId()).avec("i", a.institutionId(), UUID.class)
                .avec("cf", a.coFormateurId()).avec("par", a.attribueePar()).avec("le", a.attribueeLe())
                .lier(base.sql("INSERT INTO catalogue_attribution (id, cours_id, institution_id, co_formateur_id, "
                        + "attribuee_par, attribuee_le) VALUES (:id, :c, :i, :cf, :par, :le)"))
                .then().thenReturn(a);
    }

    @Override
    public Mono<Attribution> enregistrerRetrait(Attribution a) {
        return Parametres.de().avec("id", a.id()).avec("le", a.retireeLe()).avec("par", a.retireePar())
                .avec("m", a.motifRetrait(), String.class)
                .lier(base.sql("UPDATE catalogue_attribution SET retiree_le = :le, retiree_par = :par, "
                        + "motif_retrait = :m WHERE id = :id AND retiree_le IS NULL"))
                .fetch().rowsUpdated().flatMap(n -> n == 0
                        ? Mono.error(new OptimisticLockingFailureException("Attribution retirée entre-temps."))
                        : Mono.just(a));
    }

    @Override
    public Mono<Attribution> active(UUID coursId, String coFormateurId) {
        return base.sql(CHAMPS + "WHERE cours_id = :c AND co_formateur_id = :cf AND retiree_le IS NULL")
                .bind("c", coursId).bind("cf", coFormateurId)
                .map((row, meta) -> lire(row)).one();
    }

    @Override
    public Flux<Attribution> actives(UUID coursId) {
        return base.sql(CHAMPS + "WHERE cours_id = :c AND retiree_le IS NULL ORDER BY attribuee_le, id")
                .bind("c", coursId).map((row, meta) -> lire(row)).all();
    }

    @Override
    public Flux<Attribution> activesDe(String coFormateurId) {
        return base.sql(CHAMPS + "WHERE co_formateur_id = :cf AND retiree_le IS NULL ORDER BY attribuee_le DESC, id")
                .bind("cf", coFormateurId).map((row, meta) -> lire(row)).all();
    }

    private static Attribution lire(Readable row) {
        return new Attribution(row.get("id", UUID.class), row.get("cours_id", UUID.class),
                row.get("institution_id", UUID.class), row.get("co_formateur_id", String.class),
                row.get("attribuee_par", String.class), row.get("attribuee_le", Instant.class),
                row.get("retiree_le", Instant.class), row.get("retiree_par", String.class),
                row.get("motif_retrait", String.class));
    }
}
