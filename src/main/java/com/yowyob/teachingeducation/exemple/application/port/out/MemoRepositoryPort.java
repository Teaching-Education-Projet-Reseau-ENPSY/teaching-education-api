package com.yowyob.teachingeducation.exemple.application.port.out;

import com.yowyob.teachingeducation.exemple.domain.Memo;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Persistance des mémos. Règle d'isolation : CHAQUE méthode de lecture ou de modification prend
 * l'institution en paramètre et filtre dessus. Il n'existe pas de {@code trouver(id)} seul.
 */
public interface MemoRepositoryPort {

    Mono<Memo> enregistrer(Memo memo);

    Mono<Memo> trouver(UUID memoId, UUID institutionId);

    Flux<Memo> page(UUID institutionId, PageDemandee page);

    Mono<Long> compter(UUID institutionId);

    Mono<Void> supprimer(UUID memoId, UUID institutionId);
}
