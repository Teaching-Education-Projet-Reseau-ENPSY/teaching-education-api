package com.yowyob.teachingeducation.acces.application.port.in;

import com.yowyob.teachingeducation.acces.domain.OrigineDroit;
import reactor.core.publisher.Mono;

/** Révocations déclenchées par les autres modules. Chaque méthode renvoie le nombre de droits révoqués. */
public interface RevoquerDroitUseCase {

    /** Désinscription, retrait d'une classe, attribution retirée : on révoque tout ce que la référence a créé. */
    Mono<Long> revoquerParReference(OrigineDroit origine, String referenceOrigine, String motif);

    /** Suppression d'un compte public : tous ses droits actifs sont clos. */
    Mono<Long> revoquerTousLesDroits(String utilisateurId, String motif);
}
