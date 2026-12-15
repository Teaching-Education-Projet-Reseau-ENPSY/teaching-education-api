package com.yowyob.teachingeducation.vente.domain;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Offre d'un vendeur pour un cours : le prix de base de chaque unité et le prix P du cours
 * complet (RF-VTE-01). Toutes les grandeurs de la tarification se calculent cours par cours.
 *
 * <p>Une offre est valide si (modèle mathématique, définition 2.1) :
 * <ul>
 *   <li>S &gt; 0 (un cours entièrement gratuit ne passe pas par la vente) ;</li>
 *   <li>S/2 ≤ P ≤ S, c'est-à-dire une remise de lot r = 1 − P/S comprise entre 0 et ½ ;</li>
 *   <li>aucune unité n'est plus chère que le cours complet.</li>
 * </ul>
 *
 * <p>Les calculs sont faits en entiers exacts ({@link BigInteger}) : jamais de virgule flottante.
 */
public record Offre(UUID coursId, List<UniteTarifee> unites, long prixComplet) {

    public Offre {
        if (coursId == null) {
            throw new IllegalArgumentException("L'identifiant du cours est obligatoire.");
        }
        if (unites == null || unites.isEmpty()) {
            throw new OffreInvalideException(OffreInvalideException.OFFRE_SANS_UNITE,
                    "Une offre comporte au moins une unité.");
        }
        Map<UUID, UniteTarifee> parId = new LinkedHashMap<>();
        for (UniteTarifee u : unites) {
            if (u == null) {
                throw new IllegalArgumentException("Une unité de l'offre est absente.");
            }
            if (parId.put(u.uniteId(), u) != null) {
                throw new OffreInvalideException(OffreInvalideException.UNITE_EN_DOUBLE,
                        "L'unité " + u.uniteId() + " apparaît deux fois dans l'offre.");
            }
        }
        unites = List.copyOf(unites);
        verifier(unites, prixComplet);
    }

    private static void verifier(List<UniteTarifee> unites, long prixComplet) {
        long s = unites.stream().mapToLong(UniteTarifee::prixBase).sum();
        List<String> codes = new ArrayList<>();
        List<String> messages = new ArrayList<>();
        if (prixComplet > UniteTarifee.PRIX_MAX) {
            throw new OffreInvalideException(OffreInvalideException.PRIX_TROP_ELEVE,
                    "Un prix ne dépasse pas " + UniteTarifee.PRIX_MAX + " FCFA.");
        }
        if (s <= 0 || prixComplet <= 0) {
            codes.add(OffreInvalideException.OFFRE_GRATUITE);
            messages.add("Fixez au moins un prix d'unité et le prix du cours complet, ou rendez le cours gratuit.");
        } else {
            if (2 * prixComplet < s) {
                codes.add(OffreInvalideException.PRIX_COMPLET_TROP_BAS);
                messages.add("Le prix du cours complet doit être au moins la moitié de la somme des unités, soit "
                        + ((s + 1) / 2) + " FCFA.");
            }
            if (prixComplet > s) {
                codes.add(OffreInvalideException.PRIX_COMPLET_TROP_HAUT);
                messages.add("Le prix du cours complet ne peut pas dépasser la somme des unités, soit " + s + " FCFA.");
            }
        }
        if (unites.stream().anyMatch(u -> u.prixBase() > prixComplet)) {
            codes.add(OffreInvalideException.UNITE_PLUS_CHERE_QUE_LE_COURS);
            messages.add("Aucune unité ne peut coûter plus que le cours complet (" + prixComplet + " FCFA).");
        }
        if (!codes.isEmpty()) {
            throw new OffreInvalideException(codes, String.join(" ", messages));
        }
    }

    /** S : somme des prix de base. */
    public long sommePrixBase() {
        return unites.stream().mapToLong(UniteTarifee::prixBase).sum();
    }

    public boolean contient(UUID uniteId) {
        return unites.stream().anyMatch(u -> u.uniteId().equals(uniteId));
    }

    public long prixBase(UUID uniteId) {
        return unites.stream().filter(u -> u.uniteId().equals(uniteId)).findFirst()
                .map(UniteTarifee::prixBase)
                .orElseThrow(() -> new PanierInvalideException(PanierInvalideException.UNITE_INCONNUE,
                        "L'unité " + uniteId + " n'appartient pas à ce cours."));
    }

    public Set<UUID> idsUnites() {
        Set<UUID> ids = new java.util.LinkedHashSet<>();
        unites.forEach(u -> ids.add(u.uniteId()));
        return ids;
    }

    /**
     * Valeur facturable V̄(X) = [ max( g(c_X) ; m(X) ) ] d'un ensemble d'unités (définitions 2.2 et
     * 2.3), avec g(c) = S·c·(1 − r·c), c_X = (Σ p_i)/S, m(X) = max p_i et V̄(∅) = 0.
     *
     * <p>En posant B = Σ_{i∈X} p_i, g(c_X) = B − B²·(S − P)/S², calculé exactement sur le
     * dénominateur S². Comme m(X) est entier et l'arrondi croissant, [max(g ; m)] = max([g] ; m).
     *
     * @throws PanierInvalideException si une unité n'appartient pas à l'offre
     */
    public long valeurFacturable(Collection<UUID> ensemble) {
        if (ensemble.isEmpty()) {
            return 0;
        }
        long b = 0;
        long m = 0;
        for (UUID id : Set.copyOf(ensemble)) {
            long p = prixBase(id);
            b += p;
            m = Math.max(m, p);
        }
        BigInteger s = BigInteger.valueOf(sommePrixBase());
        BigInteger bb = BigInteger.valueOf(b);
        BigInteger s2 = s.multiply(s);
        BigInteger numerateur = bb.multiply(s2)
                .subtract(bb.multiply(bb).multiply(s.subtract(BigInteger.valueOf(prixComplet))));
        long g = arrondi(numerateur, s2);
        return Math.max(g, m);
    }

    /** [x] = ⌊x + ½⌋ pour x = n/d ≥ 0 (définition 1.1), soit ⌊(2n + d) / 2d⌋. */
    static long arrondi(BigInteger numerateur, BigInteger denominateur) {
        BigInteger deux = BigInteger.TWO;
        return numerateur.multiply(deux).add(denominateur).divide(denominateur.multiply(deux)).longValueExact();
    }
}
