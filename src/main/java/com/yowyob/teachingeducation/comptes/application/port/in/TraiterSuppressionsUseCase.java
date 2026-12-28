package com.yowyob.teachingeducation.comptes.application.port.in;

import com.yowyob.teachingeducation.comptes.domain.SuppressionCompte;
import reactor.core.publisher.Mono;

/**
 * Appels internes du module (service, tâche planifiée, filtre de sécurité). Aucun ne vérifie
 * l'utilisateur courant : l'appelant l'a déjà fait.
 */
public interface TraiterSuppressionsUseCase {

    /**
     * Supprime le compte tout de suite : demande EFFECTUEE et événement comptes.compte.supprime,
     * dans la même transaction. Rend la demande existante si une autre requête l'a déjà créée.
     */
    Mono<SuppressionCompte> effectuer(String utilisateurId);

    /** Exécute les suppressions différées dont le versement est clos ; renvoie leur nombre. */
    Mono<Long> reprendreDifferees();

    /** Vrai si le compte a été supprimé : ses jetons sont refusés (403 COMPTE_SUPPRIME). */
    Mono<Boolean> estSupprime(String utilisateurId);
}
