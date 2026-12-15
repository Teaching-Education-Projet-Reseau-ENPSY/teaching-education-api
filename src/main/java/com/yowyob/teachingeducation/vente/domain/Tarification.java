package com.yowyob.teachingeducation.vente.domain;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Tarification dégressive (RF-VTE-03), selon le chapitre 2 du « Modèle mathématique de la
 * solution ». On ne fixe pas le prix de chaque achat isolément : on fait payer la variation de la
 * valeur V̄ de l'ensemble détenu. Cela garantit que le total payé :
 * <ul>
 *   <li>ne dépend pas de l'ordre ni du découpage des achats (propriété 2.12) ;</li>
 *   <li>ne dépasse jamais le prix du cours complet (propriété 2.13) ;</li>
 *   <li>et qu'une unité ne coûte jamais plus que son prix de base (propriété 2.14).</li>
 * </ul>
 *
 * <p>Un paiement est définitif (règle 3.1) : aucun calcul ne produit un montant négatif, donc
 * aucune somme à rendre (propriété 3.2).
 */
public final class Tarification {

    /** Seuil de proposition du cours complet, en % du complément (décision D3, à valider). */
    public static final int SEUIL_PROPOSITION_POURCENT = 90;

    private Tarification() {
    }

    /**
     * Valeur acquise A = max(D ; V̄(X)) (définition 2.4). Le max avec V̄(X) protège l'apprenant
     * si le vendeur augmente ses prix : il ne paie pas la hausse des unités qu'il détient déjà.
     *
     * @param detenues unités du cours déjà détenues ; celles qui ne sont plus dans l'offre sont ignorées
     * @param dejaPaye D, total net déjà payé par l'apprenant sur ce cours
     */
    public static long valeurAcquise(Offre offre, Set<UUID> detenues, long dejaPaye) {
        if (dejaPaye < 0) {
            throw new IllegalArgumentException("Le montant déjà payé ne peut pas être négatif.");
        }
        return Math.max(dejaPaye, offre.valeurFacturable(dansLOffre(offre, detenues)));
    }

    /** Prix du passage au cours complet : max(0 ; P − A) (règle 2.6). Rien n'est jamais rendu. */
    public static long complementCoursComplet(Offre offre, Set<UUID> detenues, long dejaPaye) {
        return Math.max(0, offre.prixComplet() - valeurAcquise(offre, detenues, dejaPaye));
    }

    /**
     * Prix d'une commande Y d'unités non détenues (règle 2.5) et proposition du cours complet
     * (règle 2.7).
     *
     * @throws PanierInvalideException si une unité du panier n'appartient pas au cours ou est déjà détenue
     */
    public static Devis devis(Offre offre, Set<UUID> detenues, long dejaPaye, Set<UUID> panier) {
        Set<UUID> x = dansLOffre(offre, detenues);
        long sommePrixBase = 0;
        for (UUID id : panier) {
            if (!offre.contient(id)) {
                throw new PanierInvalideException(PanierInvalideException.UNITE_INCONNUE,
                        "L'unité " + id + " n'appartient pas à ce cours.");
            }
            if (x.contains(id)) {
                throw new PanierInvalideException(PanierInvalideException.UNITE_DEJA_DETENUE,
                        "L'unité " + id + " est déjà détenue.");
            }
            sommePrixBase += offre.prixBase(id);
        }
        long a = valeurAcquise(offre, x, dejaPaye);
        Set<UUID> union = new HashSet<>(x);
        union.addAll(panier);
        long prix = Math.max(0, offre.valeurFacturable(union) - a);
        long complement = Math.max(0, offre.prixComplet() - a);
        boolean proposer = !panier.isEmpty()
                && complement > 0
                && union.size() < offre.unites().size()
                && 100 * prix >= (long) SEUIL_PROPOSITION_POURCENT * complement;
        return new Devis(prix, sommePrixBase, Math.max(0, sommePrixBase - prix), a, complement, proposer);
    }

    private static Set<UUID> dansLOffre(Offre offre, Set<UUID> detenues) {
        Set<UUID> x = new HashSet<>();
        for (UUID id : detenues) {
            if (offre.contient(id)) {
                x.add(id);
            }
        }
        return x;
    }
}
