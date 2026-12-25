package com.yowyob.teachingeducation.catalogue.application;

import com.yowyob.teachingeducation.catalogue.application.port.out.JournalPort;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import reactor.core.publisher.Mono;

/** Journal en mémoire : « acteur:ACTION:coursId ». */
final class FauxJournal implements JournalPort {

    private final List<String> lignes = new ArrayList<>();

    @Override
    public Mono<Void> journaliser(String acteurId, String action, UUID coursId, String detail) {
        lignes.add(acteurId + ":" + action + ":" + coursId);
        return Mono.empty();
    }

    List<String> lignes() {
        return List.copyOf(lignes);
    }
}
