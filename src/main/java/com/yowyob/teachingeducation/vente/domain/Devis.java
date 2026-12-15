package com.yowyob.teachingeducation.vente.domain;

/**
 * Résultat du calcul du prix d'un panier sur un cours (règles 2.5 à 2.7).
 *
 * @param prix                 montant à payer pour le panier : max(0 ; V̄(X ∪ Y) − A)
 * @param sommePrixBase        somme des prix de base des unités du panier (prix sans remise)
 * @param economie             sommePrixBase − prix, jamais négatif (propriété 2.14)
 * @param valeurAcquise        A = max(D ; V̄(X))
 * @param complement           prix du passage au cours complet : max(0 ; P − A)
 * @param proposerCoursComplet vrai quand le prix du panier atteint 90 % du complément (règle 2.7)
 */
public record Devis(long prix, long sommePrixBase, long economie, long valeurAcquise, long complement,
                    boolean proposerCoursComplet) {
}
