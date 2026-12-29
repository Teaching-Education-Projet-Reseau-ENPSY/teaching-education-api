package com.yowyob.teachingeducation.campus.adapter.out.persistence;

import com.yowyob.teachingeducation.campus.application.port.out.ProgrammeCoursRepositoryPort;
import com.yowyob.teachingeducation.campus.domain.ProgrammeCours;
import java.util.UUID;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Repository
class ProgrammeCoursRepositoryAdapter implements ProgrammeCoursRepositoryPort {

    private final DatabaseClient db;

    ProgrammeCoursRepositoryAdapter(DatabaseClient db) {
        this.db = db;
    }

    @Override
    public Mono<ProgrammeCours> enregistrer(ProgrammeCours lien) {
        return db.sql("""
                INSERT INTO campus_programme_cours (id, institution_id, programme_id, cours_id)
                VALUES (:id, :institutionId, :programmeId, :coursId)
                """)
                .bind("id", lien.id())
                .bind("institutionId", lien.institutionId())
                .bind("programmeId", lien.programmeId())
                .bind("coursId", lien.coursId())
                .fetch()
                .rowsUpdated()
                .thenReturn(lien);
    }

    @Override
    public Flux<ProgrammeCours> listerParProgramme(UUID programmeId, UUID institutionId) {
        return db.sql("""
                SELECT id, institution_id, programme_id, cours_id
                FROM campus_programme_cours
                WHERE programme_id = :programmeId AND institution_id = :institutionId
                """)
                .bind("programmeId", programmeId)
                .bind("institutionId", institutionId)
                .map((row, meta) -> new ProgrammeCours(
                        row.get("id", UUID.class),
                        row.get("institution_id", UUID.class),
                        row.get("programme_id", UUID.class),
                        row.get("cours_id", UUID.class)))
                .all();
    }

    @Override
    public Mono<Void> supprimer(UUID programmeId, UUID coursId, UUID institutionId) {
        return db.sql("""
                DELETE FROM campus_programme_cours
                WHERE programme_id = :programmeId AND cours_id = :coursId AND institution_id = :institutionId
                """)
                .bind("programmeId", programmeId)
                .bind("coursId", coursId)
                .bind("institutionId", institutionId)
                .fetch()
                .rowsUpdated()
                .then();
    }
}