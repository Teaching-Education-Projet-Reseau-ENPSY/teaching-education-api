package com.yowyob.teachingeducation.catalogue.adapter.out.acces;

import com.yowyob.teachingeducation.acces.application.port.in.VerifierLectureUseCase;
import com.yowyob.teachingeducation.catalogue.application.port.out.DroitsLecturePort;
import java.util.UUID;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/** La règle « peut lire ? » de M8, appelée par son port d'entrée. */
@Component
class DroitsLectureAcces implements DroitsLecturePort {

    private final VerifierLectureUseCase lecture;

    DroitsLectureAcces(VerifierLectureUseCase lecture) {
        this.lecture = lecture;
    }

    @Override
    public Mono<String> refus(UUID uniteId) {
        return lecture.verifier(uniteId.toString())
                .flatMap(decision -> decision.autorisee() ? Mono.<String>empty() : Mono.just(decision.motif().name()));
    }
}
