package com.yowyob.teachingeducation.catalogue.application.port.out;

import reactor.core.publisher.Mono;

/**
 * Lien de lecture signé et de courte durée d'un fichier stocké par le Kernel.
 *
 * <p>Le core FILE n'est appelé que par la façade du module plateforme (M9) : l'adaptateur de ce
 * port la délèguera. Tant qu'elle n'existe pas, l'adaptateur renvoie un {@code Mono} vide.
 */
public interface LienLecturePort {

    Mono<String> lienSigne(String fichierId);
}
