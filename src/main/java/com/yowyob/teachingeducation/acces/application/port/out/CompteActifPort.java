package com.yowyob.teachingeducation.acces.application.port.out;

import reactor.core.publisher.Mono;

/** Vrai si le compte n'est ni suspendu, ni bloqué, ni supprimé (suspension : module plateforme, M9). */
public interface CompteActifPort {
    Mono<Boolean> estActif(String utilisateurId);
}
