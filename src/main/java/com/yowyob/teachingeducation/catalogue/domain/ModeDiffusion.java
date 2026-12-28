package com.yowyob.teachingeducation.catalogue.domain;

/**
 * Où un cours est diffusé (RF-CTN-02).
 *
 * <ul>
 *   <li>{@link #PRIVE_CAMPUS} : réservé aux membres d'UNE institution, jamais indexé ni visible
 *       dans le catalogue public (RNF-06) ;</li>
 *   <li>{@link #PUBLIC_GRATUIT} et {@link #PUBLIC_PAYANT} : place de marché. Le prix n'est PAS
 *       porté par ce module : il appartient au module {@code vente} (offre versionnée).</li>
 * </ul>
 */
public enum ModeDiffusion {
    PRIVE_CAMPUS, PUBLIC_GRATUIT, PUBLIC_PAYANT;

    public boolean estPublic() {
        return this != PRIVE_CAMPUS;
    }
}
