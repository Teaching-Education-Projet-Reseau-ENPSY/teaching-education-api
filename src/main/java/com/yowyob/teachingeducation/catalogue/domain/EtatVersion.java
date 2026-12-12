package com.yowyob.teachingeducation.catalogue.domain;

/**
 * Cycle de vie d'UNE VERSION de cours (le cours lui-même n'a pas d'état : sa version publiée reste
 * en ligne pendant qu'une nouvelle version est en revue, CU36).
 *
 * <pre>
 *   BROUILLON → EN_REVUE → PUBLIE → RETIRE
 *                  ↓          ↓
 *               REFUSE     REMPLACEE   (une version plus récente a été publiée)
 *            (resoumise après correction)
 * </pre>
 *
 * {@code REMPLACEE} s'ajoute aux valeurs du diagramme d'états du cahier de conception : sans elle,
 * deux versions seraient « publiées » en même temps. À faire valider (voir notes de livraison).
 */
public enum EtatVersion {
    BROUILLON, EN_REVUE, PUBLIE, REFUSE, RETIRE, REMPLACEE;

    /** Seules ces versions se modifient ; une version publiée est figée (achats, RF-CTN-01). */
    public boolean modifiable() {
        return this == BROUILLON || this == REFUSE;
    }

    /** Version en cours de travail : au plus une par cours. */
    public boolean ouverte() {
        return this == BROUILLON || this == EN_REVUE || this == REFUSE;
    }
}
