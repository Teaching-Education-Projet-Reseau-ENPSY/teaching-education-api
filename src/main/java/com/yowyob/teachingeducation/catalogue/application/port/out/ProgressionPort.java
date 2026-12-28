package com.yowyob.teachingeducation.catalogue.application.port.out;

import java.util.Set;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Progression des apprenants, tenue par M8 (acces). Adaptateur PROVISOIRE tant que M8 ne l'expose
 * pas : personne n'a rien terminé, donc aucune attestation n'est délivrable.
 */
public interface ProgressionPort {

    /** L'apprenant a-t-il terminé toutes les unités données du cours ? (vrai si l'ensemble est vide) */
    Mono<Boolean> aTermine(String apprenantId, UUID coursId, Set<UUID> unites);

    /** Apprenants qui ont terminé toutes les unités données du cours. */
    Flux<String> ontTermine(UUID coursId, Set<UUID> unites);
}
