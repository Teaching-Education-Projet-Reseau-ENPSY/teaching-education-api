package com.yowyob.teachingeducation.catalogue.application.port.out;

import java.util.Set;
import java.util.UUID;
import reactor.core.publisher.Mono;

/** Progression des apprenants, tenue par M8 (acces). */
public interface ProgressionPort {

    /**
     * L'apprenant a-t-il suivi le cours ? Avec des unités obligatoires : toutes terminées. Sans unité
     * obligatoire : au moins une unité de la version commencée, ou un droit actif chez M8 sur l'une
     * d'elles. Jamais vrai pour un apprenant que M8 ne connaît pas, ni pour une version sans unité.
     *
     * @param obligatoires unités obligatoires de la version
     * @param unites       toutes les unités de la version
     */
    Mono<Boolean> aTermine(String apprenantId, UUID coursId, Set<UUID> obligatoires, Set<UUID> unites);
}
