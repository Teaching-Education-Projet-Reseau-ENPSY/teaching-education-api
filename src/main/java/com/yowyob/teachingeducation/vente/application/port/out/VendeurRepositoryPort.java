package com.yowyob.teachingeducation.vente.application.port.out;

import com.yowyob.teachingeducation.vente.domain.CompteVendeur;
import reactor.core.publisher.Mono;

/** Table {@code vente_compte_vendeur} : organisation et portefeuille de chaque vendeur. */
public interface VendeurRepositoryPort {

    Mono<CompteVendeur> trouver(String vendeurId);

    Mono<Void> enregistrer(CompteVendeur compte);
}
