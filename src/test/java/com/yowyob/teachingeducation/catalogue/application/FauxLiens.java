package com.yowyob.teachingeducation.catalogue.application;

import com.yowyob.teachingeducation.catalogue.application.port.out.LienLecturePort;
import reactor.core.publisher.Mono;

/** Aucun lien signé en test : l'aperçu d'un fichier est alors renvoyé sans lienLecture. */
final class FauxLiens implements LienLecturePort {

    @Override
    public Mono<String> lienSigne(String fichierId) {
        return Mono.empty();
    }
}
