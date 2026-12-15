package com.yowyob.teachingeducation.acces.application.port.out;

import com.yowyob.teachingeducation.acces.domain.DroitAcces;
import com.yowyob.teachingeducation.acces.domain.OrigineDroit;
import com.yowyob.teachingeducation.acces.domain.TypeCible;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface DroitAccesRepositoryPort {

    /**
     * Enregistre un nouveau droit. Si un droit identique existe déjà (même utilisateur, cible,
     * origine et référence), renvoie l'existant, y compris à l'intérieur d'une transaction.
     */
    Mono<DroitAcces> enregistrer(DroitAcces droit);

    Mono<DroitAcces> trouverIdempotent(
            String utilisateurId, TypeCible cibleType, String cibleId, OrigineDroit origine, String referenceOrigine);

    /** Droits actifs de l'utilisateur sur l'unité ou sur son cours. */
    Flux<DroitAcces> droitsActifsPourUnite(String utilisateurId, String uniteId, String coursId);

    /** Droits actifs ou suspendus créés par cette référence. */
    Flux<DroitAcces> nonRevoquesParReference(OrigineDroit origine, String referenceOrigine);

    /** Droits actifs ou suspendus de l'utilisateur. */
    Flux<DroitAcces> nonRevoquesDe(String utilisateurId);

    Mono<DroitAcces> mettreAJour(DroitAcces droit);
}
