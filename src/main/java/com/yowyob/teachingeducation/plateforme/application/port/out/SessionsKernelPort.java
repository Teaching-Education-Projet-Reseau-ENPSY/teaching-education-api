package com.yowyob.teachingeducation.plateforme.application.port.out;

import reactor.core.publisher.Mono;

public interface SessionsKernelPort {

    Mono<Void> revoquerSessions(String utilisateurId);
}
