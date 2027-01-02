package com.yowyob.teachingeducation.catalogue.adapter.out.persistence;

import com.yowyob.teachingeducation.catalogue.application.port.out.NotesUnitesPort;
import java.time.Instant;
import java.util.UUID;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Component
class NotesUnitesAdapter implements NotesUnitesPort {

    private final DatabaseClient base;

    NotesUnitesAdapter(DatabaseClient base) {
        this.base = base;
    }

    @Override
    public Mono<Void> ecrire(UUID versionId, UUID uniteId, String note, String par, Instant le) {
        return base.sql("INSERT INTO catalogue_note_unite (version_id, unite_id, note, ecrite_par, ecrite_le) "
                        + "VALUES (:v, :u, :n, :p, :le) ON CONFLICT (version_id, unite_id) "
                        + "DO UPDATE SET note = :n, ecrite_par = :p, ecrite_le = :le")
                .bind("v", versionId).bind("u", uniteId).bind("n", note).bind("p", par).bind("le", le).then();
    }

    @Override
    public Flux<Note> notes(UUID uniteId) {
        return base.sql("SELECT version_id, note, ecrite_par, ecrite_le FROM catalogue_note_unite WHERE unite_id = :u")
                .bind("u", uniteId)
                .map((row, meta) -> new Note(row.get("version_id", UUID.class), row.get("note", String.class),
                        row.get("ecrite_par", String.class), row.get("ecrite_le", Instant.class)))
                .all();
    }
}
