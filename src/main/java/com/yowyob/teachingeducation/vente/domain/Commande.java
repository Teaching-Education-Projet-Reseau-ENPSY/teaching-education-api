package com.yowyob.teachingeducation.vente.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Commande d'un apprenant (cahier de conception, figure 2.11). Le montant est figé à la
 * validation du panier ; une sous-commande par vendeur ; expiration sans confirmation après
 * {@code expiration} (24 heures, RNF-03). Un paiement confirmé est définitif.
 *
 * @param avoirUtilise part du montant couverte par l'avoir de l'apprenant
 * @param regleLe      instant du passage à un état final (payée, échouée, compensée), ou nul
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

    /** Commande créée à la validation d'un devis encore valide. */
    public static Commande depuis(DevisAchat devis, long avoirDisponible, Instant maintenant, Duration expiration) {
        List<LigneCommande> lignes = devis.lignes().stream().map(LigneCommande::depuis).toList();
        long total = lignes.stream().mapToLong(LigneCommande::montant).sum();
        long avoir = Math.max(0, Math.min(avoirDisponible, total));
        return new Commande(UUID.randomUUID(), devis.acheteurId(), devis.id(), EtatCommande.EN_ATTENTE, lignes, avoir,
                maintenant, maintenant.plus(expiration), null);
    }

    public long montantTotal() {
        return lignes.stream().mapToLong(LigneCommande::montant).sum();
    }

    /** Ce qui reste à payer par Mobile Money, après déduction de l'avoir. */
    public long montantAPayer() {
        return montantTotal() - avoirUtilise;
    }

    public boolean estDe(String utilisateurId) {
        return acheteurId.equals(utilisateurId);
    }

    /** Une commande en attente dont le délai est écoulé doit expirer. */
    public boolean estPerimee(Instant maintenant) {
        return etat == EtatCommande.EN_ATTENTE && !maintenant.isBefore(expireLe);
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

    /** Une sous-commande par vendeur, dans l'ordre des lignes. */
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

    public Commande payee(Instant le) {
        exiger(etat == EtatCommande.EN_ATTENTE || etat == EtatCommande.EXPIREE, "payée");
        return vers(EtatCommande.PAYEE, le);
    }

    public Commande echouee(Instant le) {
        exiger(etat == EtatCommande.EN_ATTENTE, "échouée");
        return vers(EtatCommande.ECHOUEE, le);
    }

    public Commande expiree() {
        exiger(etat == EtatCommande.EN_ATTENTE, "expirée");
        return new Commande(id, acheteurId, devisId, EtatCommande.EXPIREE, lignes, avoirUtilise, creeLe, expireLe, null);
    }

    public Commande compensee(Instant le) {
        exiger(etat == EtatCommande.EN_ATTENTE || etat == EtatCommande.EXPIREE || etat == EtatCommande.ECHOUEE,
                "compensée");
        return vers(EtatCommande.COMPENSEE, le);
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
