package com.yowyob.teachingeducation.acces.domain;

/** Comptes du registre. Le solde d'un compte est la somme algébrique de ses écritures. */
public final class Comptes {

    /** Argent confirmé par le prestataire de paiement, avant toute affectation. */
    public static final String ENCAISSEMENT = "ENCAISSEMENT";

    /** Ventes dont la répartition (commission, partenaires, vendeur) reste à faire. */
    public static final String VENTES_A_REPARTIR = "VENTES_A_REPARTIR";

    /** Contrepartie des ventes dont le séquestre est libéré : le Kernel a versé les parts, le registre constate. */
    public static final String SEQUESTRE_LIBERE = "SEQUESTRE_LIBERE";

    /** Commissions de la plateforme (part PLATFORM des séquestres libérés). */
    public static final String COMMISSION_PLATEFORME = "COMMISSION_PLATEFORME";

    private static final String PREFIXE_REVENU = "REVENU_VENDEUR:";
    private static final String PREFIXE_AVOIR = "AVOIR:";

    private Comptes() {
    }

    /** Chiffre d'affaires d'un vendeur (part MERCHANT des séquestres libérés). */
    public static String revenuVendeur(String vendeurId) {
        if (vendeurId == null || vendeurId.isBlank()) {
            throw new IllegalArgumentException("vendeurId est obligatoire");
        }
        return PREFIXE_REVENU + vendeurId;
    }

    /** Avoir d'un apprenant : argent encaissé non alloué, sans commission ni part vendeur (règle 3.3). */
    public static String avoir(String apprenantId) {
        if (apprenantId == null || apprenantId.isBlank()) {
            throw new IllegalArgumentException("apprenantId est obligatoire");
        }
        return PREFIXE_AVOIR + apprenantId;
    }
}
