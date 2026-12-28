package com.yowyob.teachingeducation.catalogue.domain;

/**
 * Deux statuts distincts d'une formation (TE-09-08, TE-15-04) : {@code reconnue} (justificatifs
 * acceptés par la plateforme) et {@code certifiante} (une institution vérifiée en délivre les
 * documents pour la version publiée).
 */
public record BadgesCours(boolean reconnue, boolean certifiante) {

    public static BadgesCours aucun() {
        return new BadgesCours(false, false);
    }
}
