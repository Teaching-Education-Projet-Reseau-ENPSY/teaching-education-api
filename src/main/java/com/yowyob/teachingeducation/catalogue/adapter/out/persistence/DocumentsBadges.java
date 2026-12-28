package com.yowyob.teachingeducation.catalogue.adapter.out.persistence;

/**
 * Expressions SQL des badges d'une formation (TE-09-08), sur les alias {@code c} (cours) et
 * {@code v} (version) : reconnue (dernière décision de reconnaissance acceptée, tout le cours) et
 * certifiante (règle d'une institution VÉRIFIÉE sur cette version).
 */
final class DocumentsBadges {

    static final String RECONNUE = "EXISTS (SELECT 1 FROM catalogue_reconnaissance rc WHERE rc.cours_id = c.id "
            + "AND rc.etat = 'ACCEPTEE')";
    static final String CERTIFIANTE = "EXISTS (SELECT 1 FROM certification_regle g JOIN certification_emetteur e "
            + "ON e.institution_id = g.institution_id AND e.etat = 'VERIFIEE' WHERE g.cours_id = c.id "
            + "AND g.numero = v.numero)";

    /** Certifiante par l'institution {@code :certifiee_par} (émetteur vérifié), sur cette version. */
    static final String CERTIFIEE_PAR = "EXISTS (SELECT 1 FROM certification_regle g2 JOIN certification_emetteur e2 "
            + "ON e2.institution_id = g2.institution_id AND e2.etat = 'VERIFIEE' WHERE g2.cours_id = c.id "
            + "AND g2.numero = v.numero AND g2.institution_id = :certifiee_par)";

    private DocumentsBadges() {
    }
}
