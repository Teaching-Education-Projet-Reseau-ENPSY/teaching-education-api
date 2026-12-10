package com.yowyob.teachingeducation.acces.application.port.in;

import com.yowyob.teachingeducation.acces.domain.DroitAcces;
import com.yowyob.teachingeducation.acces.domain.OrigineDroit;
import com.yowyob.teachingeducation.acces.domain.TypeCible;
import java.time.Instant;
import reactor.core.publisher.Mono;

/**
 * Appelé par les autres modules : vente (paiement confirmé), campus (inscription, classe),
 * catalogue (attribution de co-formateur). Idempotent : rejouer la même demande renvoie le
 * droit déjà créé, sans en créer un second (RNF-03).
 */
public interface AccorderDroitUseCase {

    Mono<DroitAcces> accorder(AccorderDroitCommande commande);

    /**
     * @param institutionId nul pour un droit public (achat), obligatoire pour une inscription ou une classe
     * @param referenceOrigine identifiant de ce qui crée le droit : paiement, inscription, classe, attribution
     * @param debut si nul, le droit commence à l'instant de la demande
     * @param fin nulle si le droit n'a pas de date de fin
     */
    record AccorderDroitCommande(
            String utilisateurId,
            TypeCible cibleType,
            String cibleId,
            String institutionId,
            OrigineDroit origine,
            String referenceOrigine,
            Instant debut,
            Instant fin) {
    }
}
