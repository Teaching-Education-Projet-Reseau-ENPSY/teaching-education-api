package com.yowyob.teachingeducation.shared.evenement;

import java.util.Set;
import reactor.core.publisher.Mono;

/**
 * Un module qui réagit à des événements déclare un bean qui implémente cette interface, dans son
 * {@code adapter/in/evenement}.
 *
 * <p>Garanties du socle :
 * <ul>
 * <li>chaque événement est traité <b>au plus une fois avec succès</b> par abonné : l'accusé de
 * traitement (boîte de réception) est écrit dans la même transaction que les écritures de
 * {@link #traiter} ;</li>
 * <li>si {@link #traiter} échoue, tout est annulé et l'événement est représenté plus tard (délai
 * croissant), jusqu'à {@code teaching.evenements.tentatives-max} fois, puis il passe en échec ;</li>
 * <li>l'ordre n'est garanti que dans un même lot ; un abonné ne doit pas en dépendre.</li>
 * </ul>
 *
 * <p>{@link #traiter} s'exécute hors requête HTTP : pas de {@code ContexteRequete}. Utilisez les
 * ports internes des modules (ceux qui ne vérifient pas l'utilisateur courant).
 */
public interface AbonneEvenement {

    /** Nom stable et unique de l'abonné, ex. {@code acces.droits-apres-paiement}. Ne jamais le changer. */
    String nom();

    /** Types d'événements reçus. */
    Set<String> types();

    Mono<Void> traiter(EvenementRecu evenement);
}
