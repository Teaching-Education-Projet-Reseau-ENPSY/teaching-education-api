package com.yowyob.teachingeducation.vente.domain;

import java.util.Set;
import java.util.UUID;

/**
 * Prix d'un article du panier (unités d'un cours), calculé par la tarification dégressive.
 *
 * @param versionOffre    version de l'offre utilisée pour le calcul
 * @param uniteIds        unités facturées (non encore détenues)
 * @param coursComplet    vrai pour un passage au cours complet (CU30)
 * @param prix            montant de la ligne, garanti jusqu'à l'expiration du devis
 * @param empreinteDroits version des droits de l'apprenant sur ce cours au moment du devis
 */
public record LigneDevis(UUID coursId, String vendeurId, int versionOffre, Set<UUID> uniteIds, boolean coursComplet,
        long prix, long sommePrixBase, long complement, boolean proposerCoursComplet, String empreinteDroits) {

    public LigneDevis {
        if (coursId == null || vendeurId == null || empreinteDroits == null) {
            throw new IllegalArgumentException("Ligne de devis incomplète.");
        }
        if (prix < 0 || sommePrixBase < 0 || complement < 0) {
            throw new IllegalArgumentException("Un montant de devis ne peut pas être négatif.");
        }
        uniteIds = Set.copyOf(uniteIds);
        if (uniteIds.isEmpty()) {
            throw new IllegalArgumentException("Une ligne de devis porte au moins une unité.");
        }
    }

    /**
     * @param situation situation enregistrée de l'acheteur ; le prix utilise {@link SituationAcheteur#pour},
     *                  l'empreinte retient la situation enregistrée
     */
    public static LigneDevis depuis(CoursVendable cours, OffreVendeur offre, SituationAcheteur situation,
            Set<UUID> panier, boolean coursComplet) {
        SituationAcheteur effective = situation.pour(cours);
        offre.verifierArticle(panier, coursComplet, effective.detenues());
        Devis d = Tarification.devis(offre.offre(), effective.detenues(), effective.dejaPaye(), panier);
        boolean proposer = d.proposerCoursComplet() && offre.modeVente() == ModeVente.MIXTE;
        return new LigneDevis(cours.coursId(), cours.vendeurId(), offre.version(), panier, coursComplet, d.prix(),
                d.sommePrixBase(), d.complement(), proposer, situation.empreinte());
    }
}
