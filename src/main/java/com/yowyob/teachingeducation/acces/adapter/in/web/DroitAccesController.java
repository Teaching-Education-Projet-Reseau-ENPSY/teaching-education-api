package com.yowyob.teachingeducation.acces.adapter.in.web;

import com.yowyob.teachingeducation.acces.application.port.in.VerifierLectureUseCase;
import com.yowyob.teachingeducation.acces.domain.DecisionLecture;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/api/acces")
class DroitAccesController {

    private final VerifierLectureUseCase verifierLecture;

    DroitAccesController(VerifierLectureUseCase verifierLecture) {
        this.verifierLecture = verifierLecture;
    }

    /** Dit si l'utilisateur connecté peut lire l'unité, et sinon pourquoi. */
    @GetMapping("/unites/{uniteId}/autorisation")
    Mono<AutorisationReponse> autorisation(@PathVariable String uniteId) {
        return verifierLecture.verifier(uniteId).map(AutorisationReponse::depuis);
    }

    record AutorisationReponse(boolean autorisee, String motifRefus) {
        static AutorisationReponse depuis(DecisionLecture d) {
            return new AutorisationReponse(d.autorisee(), d.motif() == null ? null : d.motif().name());
        }
    }
}
