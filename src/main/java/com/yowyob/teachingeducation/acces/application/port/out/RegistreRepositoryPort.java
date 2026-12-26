package com.yowyob.teachingeducation.acces.application.port.out;

import com.yowyob.teachingeducation.acces.domain.EvenementComptable;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Registre des écritures, en ajout seul. */
public interface RegistreRepositoryPort {

    /** Ajoute l'événement. Renvoie faux, sans rien écrire, si sa clé existe déjà. */
    Mono<Boolean> ajouter(EvenementComptable evenement);

    Mono<Boolean> existe(String evenementCle);

    /** Somme algébrique (crédits moins débits) des écritures du compte. */
    Mono<Long> solde(String compte);

    /** Somme algébrique des écritures du compte créées entre {@code du} (inclus) et {@code au} (exclu) ; bornes nulles = sans limite. */
    Mono<Long> soldeEntre(String compte, java.time.Instant du, java.time.Instant au);

    /** L'événement tel qu'il a été enregistré (pour le corriger par écritures inverses) ; vide s'il n'existe pas. */
    Mono<EvenementComptable> lire(String evenementCle);

    /** Verrou jusqu'à la fin de la transaction : deux opérations sur le même compte ne se croisent pas. */
    Mono<Void> verrouiller(String compte);

    Flux<String> evenementsDesequilibres();
}
