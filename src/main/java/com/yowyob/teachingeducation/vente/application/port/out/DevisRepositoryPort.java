package com.yowyob.teachingeducation.vente.application.port.out;

import com.yowyob.teachingeducation.vente.domain.DevisAchat;
import java.util.UUID;
import reactor.core.publisher.Mono;

/** Devis : chaque lecture filtre sur l'acheteur. */
public interface DevisRepositoryPort {

    Mono<DevisAchat> enregistrer(DevisAchat devis);

    Mono<DevisAchat> trouver(UUID devisId, String acheteurId);

    Mono<Void> supprimerDe(String acheteurId);
}
