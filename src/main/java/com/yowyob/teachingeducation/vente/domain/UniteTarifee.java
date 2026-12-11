package com.yowyob.teachingeducation.vente.domain;

import java.util.UUID;

/**
 * Une unité d'un cours (vidéo, document, quiz…) et son prix de base p_i, fixé par le vendeur.
 *
 * <p>Les montants sont en francs CFA, monnaie sans subdivision : un prix est un entier naturel
 * (modèle mathématique, § 1.1).
 */
public record UniteTarifee(UUID uniteId, long prixBase) {

    public UniteTarifee {
        if (uniteId == null) {
            throw new IllegalArgumentException("L'identifiant de l'unité est obligatoire.");
        }
        if (prixBase < 0) {
            throw new OffreInvalideException(OffreInvalideException.PRIX_UNITE_NEGATIF,
                    "Le prix d'une unité ne peut pas être négatif.");
        }
    }
}
