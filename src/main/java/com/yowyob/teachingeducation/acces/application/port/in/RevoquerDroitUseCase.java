package com.yowyob.teachingeducation.acces.application.port.in;

import com.yowyob.teachingeducation.acces.domain.OrigineDroit;
import com.yowyob.teachingeducation.acces.domain.TypeCible;
import java.util.Collection;
import reactor.core.publisher.Mono;

/** Révocations déclenchées par les autres modules. Chaque méthode renvoie le nombre de droits révoqués. */
public interface RevoquerDroitUseCase {

    /** Désinscription, retrait d'une classe, attribution retirée : on révoque tout ce que la référence a créé. */
    Mono<Long> revoquerParReference(OrigineDroit origine, String referenceOrigine, String motif);

    /**
     * Remboursement d'une partie d'un paiement (un séquestre sur plusieurs) : on ne révoque que les droits
     * de cette référence qui portent sur ces cibles. Les autres droits du paiement restent actifs.
     */
    Mono<Long> revoquerParReferenceEtCibles(OrigineDroit origine, String referenceOrigine,
            Collection<Cible> cibles, String motif);

    record Cible(TypeCible type, String id) {
    }

    /** Suppression d'un compte public : tous ses droits actifs sont clos. */
    Mono<Long> revoquerTousLesDroits(String utilisateurId, String motif);
}
