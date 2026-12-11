package com.yowyob.teachingeducation.vente.application.port.out;

import com.yowyob.teachingeducation.vente.domain.EtatPaiement;
import com.yowyob.teachingeducation.vente.domain.Paiement;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface PaiementRepositoryPort {

    /** {@code false} si un paiement porte déjà cette clé d'idempotence. */
    Mono<Boolean> inserer(Paiement paiement);

    Mono<Paiement> trouver(UUID paiementId, String acheteurId);

    /** Lecture interne, sans contrôle de l'acheteur. */
    Mono<Paiement> trouver(UUID paiementId);

    /** Paiement portant cette clé (un seul par commande). */
    Mono<Paiement> parCle(String cleIdempotence);

    Mono<Void> enregistrerSession(UUID paiementId, String sessionId);

    /** Transition conditionnelle : {@code true} seulement si le paiement était dans l'un des états attendus. */
    Mono<Boolean> changerEtat(Paiement nouveau, Set<EtatPaiement> attendus);

    /** Paiements en cours créés avant {@code avant}, à rapprocher. */
    Flux<Paiement> aRapprocher(Instant avant, int lot);

    Mono<Void> effacerNumeros(String acheteurId);
}
