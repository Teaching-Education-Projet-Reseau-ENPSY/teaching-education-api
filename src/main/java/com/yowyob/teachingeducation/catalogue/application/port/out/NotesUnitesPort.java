package com.yowyob.teachingeducation.catalogue.application.port.out;

import java.time.Instant;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Notes de version des unités, par version du cours. */
public interface NotesUnitesPort {

    /** Crée ou remplace la note de l'unité dans cette version. */
    Mono<Void> ecrire(UUID versionId, UUID uniteId, String note, String par, Instant le);

    Flux<Note> notes(UUID uniteId);

    record Note(UUID versionId, String note, String par, Instant le) {
    }
}
