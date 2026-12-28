package com.yowyob.teachingeducation.catalogue.application.port.out;

import java.util.UUID;
import reactor.core.publisher.Mono;

/** Journal des actions sensibles (RF-ADM-01), tenu par le module plateforme (M9). */
public interface JournalPort {

    Mono<Void> journaliser(String acteurId, String action, UUID coursId, String detail);
}
