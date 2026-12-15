package com.yowyob.teachingeducation.plateforme.application.port.in;

import com.yowyob.teachingeducation.plateforme.domain.ActionJournal;
import reactor.core.publisher.Mono;

/** Port pour que les autres modules enregistrent une action sensible. */
public interface JournaliserUseCase {

    Mono<ActionJournal> journaliser(String acteurId, String action, String cibleId, String detail, String adresseIp);
}
