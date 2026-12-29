package com.yowyob.teachingeducation.vente.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Commande d'un apprenant (cahier de conception, figure 2.11). Le montant est figé à la validation
 * du panier ; expiration sans paiement après {@code expiration} (24 heures, RNF-03).
 *
 * <p>Avec le séquestre du Kernel, une commande ne porte que les cours d'un seul vendeur : chaque
 * vendeur reçoit sa part par son propre séquestre, et un remboursement (toujours total) ne touche
 * qu'un vendeur (docs/kernel/sequestre.md, « Cas particuliers »).
 *
 * @param avoirUtilise toujours 0 depuis l'abandon de l'avoir (27/12/2026) ; gardé pour relire les
 *                     commandes déjà enregistrées
 * @param regleLe      instant du passage à un état final (payée, remboursée), ou nul
 */
public record Commande(UUID id, String acheteurId, UUID devisId, EtatCommande etat, List<LigneCommande> lignes,
        long avoirUtilise, Instant creeLe, Instant expireLe, Instant regleLe) {

    public Commande {
        if (id == null || acheteurId == null || devisId == null || etat == null || creeLe == null
                || expireLe == null) {
            throw new IllegalArgumentException("Commande incomplète.");
        }
        lignes = List.copyOf(lignes);
        if (lignes.isEmpty()) {
            throw new IllegalArgumentException("Une commande porte au moins une ligne.");
        }
        long total = lignes.stream().mapToLong(LigneCommande::montant).sum();
        if (avoirUtilise < 0 || avoirUtilise > total) {
            throw new IllegalArgumentException("L'avoir utilisé est compris entre 0 et le montant de la commande.");
        }
    }

    /**
     * Commande créée à la validation d'un devis encore valide. Refuse un panier de plusieurs vendeurs
     * ({@link PanierInvalideException#PLUSIEURS_VENDEURS}).
     */
    public static Commande depuis(DevisAchat devis, Instant maintenant, Duration expiration) {
        List<LigneCommande> lignes = devis.lignes().stream().map(LigneCommande::depuis).toList();
        exigerUnSeulVendeur(lignes.stream().map(LigneCommande::vendeurId).toList());
        return new Commande(UUID.randomUUID(), devis.acheteurId(), devis.id(), EtatCommande.EN_ATTENTE, lignes, 0,
                maintenant, maintenant.plus(expiration), null);
    }

    /** Un seul vendeur par panier : un séquestre par vendeur, et un code de confirmation par séquestre. */
    public static void exigerUnSeulVendeur(List<String> vendeurs) {
        if (new LinkedHashSet<>(vendeurs).size() > 1) {
            throw new PanierInvalideException(PanierInvalideException.PLUSIEURS_VENDEURS,
                    "Un panier ne contient que les cours d'un seul vendeur : chaque vendeur est payé par son "
                            + "propre séquestre. Passez une commande par vendeur.");
        }
    }

    public long montantTotal() {
        return lignes.stream().mapToLong(LigneCommande::montant).sum();
    }

    /** Montant mis en séquestre : tout le montant de la commande (plus d'avoir). */
    public long montantAPayer() {
        return montantTotal() - avoirUtilise;
    }

    /** Le vendeur unique de la commande. */
    public String vendeurId() {
        return lignes.get(0).vendeurId();
    }

    public boolean estDe(String utilisateurId) {
        return acheteurId.equals(utilisateurId);
    }

    /** Une commande en attente dont le délai est écoulé doit expirer. */
    public boolean estPerimee(Instant maintenant) {
        return etat == EtatCommande.EN_ATTENTE && !maintenant.isBefore(expireLe);
    }

    /** Payable : en attente et dans le délai. */
    public boolean estPayable(Instant maintenant) {
        return etat == EtatCommande.EN_ATTENTE && !estPerimee(maintenant);
    }

    public Set<UUID> toutesLesUnites() {
        Set<UUID> u = new HashSet<>();
        lignes.forEach(l -> u.addAll(l.uniteIds()));
        return u;
    }

    public Set<UUID> cours() {
        Set<UUID> c = new HashSet<>();
        lignes.forEach(l -> c.add(l.coursId()));
        return c;
    }

    /**
     * Cette commande achète-t-elle quelque chose que {@code autre} a déjà acheté ? Même cours et une
     * unité commune, ou {@code autre} a pris le cours complet (les unités ajoutées plus tard sont
     * acquises sans frais, règle 2.6). Sert à la vérification qui précède la libération.
     */
    public boolean recouvre(Commande autre) {
        if (autre.id().equals(id)) {
            return false;
        }
        for (LigneCommande mienne : lignes) {
            for (LigneCommande sienne : autre.lignes()) {
                if (!mienne.coursId().equals(sienne.coursId())) {
                    continue;
                }
                if (sienne.coursComplet()) {
                    return true;
                }
                Set<UUID> communes = new HashSet<>(mienne.uniteIds());
                communes.retainAll(sienne.uniteIds());
                if (!communes.isEmpty()) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Une sous-commande par vendeur, dans l'ordre des lignes (une seule depuis le séquestre). */
    public List<SousCommande> sousCommandes() {
        Map<String, List<LigneCommande>> parVendeur = new LinkedHashMap<>();
        for (LigneCommande l : lignes) {
            parVendeur.computeIfAbsent(l.vendeurId(), v -> new ArrayList<>()).add(l);
        }
        List<SousCommande> resultat = new ArrayList<>();
        parVendeur.forEach((vendeur, ls) ->
                resultat.add(new SousCommande(vendeur, ls.stream().mapToLong(LigneCommande::montant).sum(), ls)));
        return resultat;
    }

    /** L'acheteur a saisi son code : une seule tentative à la fois. */
    public Commande enPaiement() {
        exiger(etat == EtatCommande.EN_ATTENTE, "en cours de paiement");
        return vers(EtatCommande.PAIEMENT_EN_COURS, null);
    }

    /** La tentative n'a pas mis d'argent en séquestre : la commande redevient payable. */
    public Commande redevientPayable() {
        exiger(etat == EtatCommande.PAIEMENT_EN_COURS, "de nouveau payable");
        return vers(EtatCommande.EN_ATTENTE, null);
    }

    /** Le séquestre est tenu : l'argent a quitté le portefeuille de l'acheteur. */
    public Commande payee(Instant le) {
        exiger(etat == EtatCommande.PAIEMENT_EN_COURS, "payée");
        return vers(EtatCommande.PAYEE, le);
    }

    /** Commande gratuite : payée sans séquestre. */
    public Commande payeeSansSequestre(Instant le) {
        exiger(etat == EtatCommande.EN_ATTENTE && montantAPayer() == 0, "payée sans séquestre");
        return vers(EtatCommande.PAYEE, le);
    }

    public Commande expiree() {
        exiger(etat == EtatCommande.EN_ATTENTE, "expirée");
        return vers(EtatCommande.EXPIREE, null);
    }

    /** Doublon ou cours indisponible : le séquestre est rendu en entier à l'acheteur. */
    public Commande remboursee(Instant le) {
        exiger(etat == EtatCommande.PAYEE, "remboursée");
        return vers(EtatCommande.REMBOURSEE, le);
    }

    private Commande vers(EtatCommande cible, Instant le) {
        return new Commande(id, acheteurId, devisId, cible, lignes, avoirUtilise, creeLe, expireLe, le);
    }

    private void exiger(boolean condition, String cible) {
        if (!condition) {
            throw new TransitionInterditeException("Une commande " + etat + " ne peut pas devenir " + cible + ".");
        }
    }
}
