package com.yowyob.teachingeducation.catalogue.adapter.out.plateforme;

import com.yowyob.teachingeducation.catalogue.application.port.out.JournalPort;
import com.yowyob.teachingeducation.plateforme.application.port.in.JournaliserUseCase;
import java.util.UUID;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/** Journal des actions sensibles, par le port d'entrée du module plateforme (M9). */
@Component
class JournalPlateforme implements JournalPort {

    private final JournaliserUseCase journal;

    JournalPlateforme(JournaliserUseCase journal) {
        this.journal = journal;
    }

    @Override
    public Mono<Void> journaliser(String acteurId, String action, UUID coursId, String detail) {
        return journal.journaliser(acteurId, action, coursId.toString(), detail, null).then();
    }
}
