package com.yowyob.teachingeducation.comptes.application.port.out;

import com.yowyob.teachingeducation.comptes.domain.SuppressionCompte;
import java.time.Instant;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Demandes de suppression : une par utilisateur, jamais effacées. */
public interface SuppressionRepositoryPort {

    Mono<SuppressionCompte> trouver(String utilisateurId);

    /**
     * Insère la demande. Renvoie faux, sans erreur, si une demande existe déjà pour cet utilisateur
     * (requête simultanée). N'interrompt pas la transaction en cours.
     */
    Mono<Boolean> inserer(SuppressionCompte suppression);

    /** DIFFEREE → EFFECTUEE. Faux si la demande n'était plus différée (déjà exécutée ailleurs). */
    Mono<Boolean> marquerEffectuee(String utilisateurId, Instant effectueeLe);

    /** Utilisateurs dont la suppression est différée, plus anciennes demandes d'abord. */
    Flux<String> differees(int lot);

    Mono<Boolean> estEffectuee(String utilisateurId);

    /**
     * Utilisateurs supprimés chez nous mais pas encore chez Yowyob (matrice K05c), plus anciennes
     * suppressions d'abord. Servira à la transmission quand le Kernel aura une route de suppression.
     */
    Flux<String> aTransmettreAuKernel(int lot);

    /** Marque la suppression transmise au Kernel. Faux si elle n'était pas à transmettre. */
    Mono<Boolean> marquerTransmiseAuKernel(String utilisateurId, Instant transmiseLe);
}
