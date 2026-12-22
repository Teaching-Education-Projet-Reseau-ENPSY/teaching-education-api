package com.yowyob.teachingeducation.evaluation.application.service;

import com.yowyob.teachingeducation.evaluation.domain.EvaluationRegleException;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

final class EvaluationErreurs {

    private EvaluationErreurs() {
    }

    static <T> Mono<T> traduire(Mono<T> source) {
        return source.onErrorMap(EvaluationRegleException.class,
                e -> new Erreurs.RegleMetier(e.code(), e.getMessage()));
    }

    static <T> Flux<T> traduire(Flux<T> source) {
        return source.onErrorMap(EvaluationRegleException.class,
                e -> new Erreurs.RegleMetier(e.code(), e.getMessage()));
    }

    static <T> Mono<T> executer(java.util.function.Supplier<T> action) {
        try {
            return Mono.just(action.get());
        } catch (EvaluationRegleException e) {
            return Mono.error(new Erreurs.RegleMetier(e.code(), e.getMessage()));
        }
    }
}
