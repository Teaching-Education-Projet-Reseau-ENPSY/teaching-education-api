package com.yowyob.teachingeducation.catalogue.adapter.out.provisoire;

import com.yowyob.teachingeducation.catalogue.application.port.out.ProgressionPort;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * PROVISOIRE, à remplacer quand M8 exposera la progression : personne n'a terminé de cours, donc
 * aucune attestation n'est délivrable. Un ensemble d'unités vide est trivialement terminé.
 */
@Component
class ProgressionProvisoire implements ProgressionPort {

    @Override
    public Mono<Boolean> aTermine(String apprenantId, UUID coursId, Set<UUID> unites) {
        return Mono.just(unites.isEmpty());
    }

    @Override
    public Flux<String> ontTermine(UUID coursId, Set<UUID> unites) {
        return Flux.empty();
    }
}
