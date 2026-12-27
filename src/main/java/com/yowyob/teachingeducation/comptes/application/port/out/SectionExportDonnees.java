package com.yowyob.teachingeducation.comptes.application.port.out;

import reactor.core.publisher.Mono;

/**
 * Contribution d'un module à l'archive d'export d'un compte public (CU02). Un module qui garde des
 * données personnelles d'un compte public (achats, accès aux cours, cours publiés…) déclare un bean
 * qui implémente cette interface : sa section est ajoutée à l'archive sous {@code <nom>.json}.
 *
 * <p>La section est produite en tâche de fond, sans contexte de requête : elle ne lit que les
 * données de {@code utilisateurId}.
 */
public interface SectionExportDonnees {

    /** Nom du fichier dans l'archive, sans extension : minuscules, chiffres et tirets. */
    String nom();

    /** Données sérialisables en JSON ; vide si le module n'a rien pour cet utilisateur. */
    Mono<Object> donnees(String utilisateurId);
}
