package com.yowyob.teachingeducation.acces.adapter.out.persistence;

import com.yowyob.teachingeducation.acces.application.port.out.EtatInscriptionPort;
import java.time.Instant;
import java.util.UUID;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/** Table {@code acces_inscription}. */
@Component
class EtatInscriptionR2dbcAdapter implements EtatInscriptionPort {

    private final DatabaseClient base;

    EtatInscriptionR2dbcAdapter(DatabaseClient base) {
        this.base = base;
    }

    @Override
    public Mono<Etat> lire(UUID inscriptionId) {
        return base.sql("SELECT retiree, suspendue FROM acces_inscription WHERE inscription_id = :id")
                .bind("id", inscriptionId)
                .map(ligne -> new Etat(
                        Boolean.TRUE.equals(ligne.get("retiree", Boolean.class)),
                        Boolean.TRUE.equals(ligne.get("suspendue", Boolean.class))))
                .one();
    }

    @Override
    public Mono<Void> noterRetrait(UUID inscriptionId, UUID institutionId) {
        return base.sql("""
                INSERT INTO acces_inscription (inscription_id, institution_id, retiree, suspendue)
                VALUES (:id, :institution, true, false)
                ON CONFLICT (inscription_id) DO UPDATE SET retiree = true
                """)
                .bind("id", inscriptionId)
                .bind("institution", institutionId)
                .then();
    }

    @Override
    public Mono<Void> noterSuspension(UUID inscriptionId, UUID institutionId, boolean suspendue, Instant depuis) {
        return base.sql("""
                INSERT INTO acces_inscription (inscription_id, institution_id, retiree, suspendue, depuis)
                VALUES (:id, :institution, false, :suspendue, :depuis)
                ON CONFLICT (inscription_id) DO UPDATE SET suspendue = excluded.suspendue, depuis = excluded.depuis
                WHERE acces_inscription.depuis IS NULL OR acces_inscription.depuis < excluded.depuis
                """)
                .bind("id", inscriptionId)
                .bind("institution", institutionId)
                .bind("suspendue", suspendue)
                .bind("depuis", depuis)
                .then();
    }
}
