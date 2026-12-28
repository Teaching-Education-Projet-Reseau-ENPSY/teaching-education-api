package com.yowyob.teachingeducation.acces.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Ensemble d'écritures d'un même fait (une vente, un avoir, un versement). Partie double : la somme
 * des débits est égale à celle des crédits, sinon l'événement n'existe pas.
 *
 * @param cle identifiant déterministe du fait (ex. {@code avoir-credit:<paiementId>}) : enregistrer
 *            deux fois la même clé ne crée rien de nouveau
 */
public record EvenementComptable(String cle, List<Ecriture> ecritures) {

    public EvenementComptable {
        if (cle == null || cle.isBlank()) {
            throw new IllegalArgumentException("La clé de l'événement comptable est obligatoire");
        }
        ecritures = List.copyOf(ecritures);
        if (ecritures.size() < 2) {
            throw new IllegalArgumentException("Un événement comptable compte au moins deux écritures");
        }
        long somme = 0;
        for (Ecriture e : ecritures) {
            if (!e.evenementCle().equals(cle)) {
                throw new IllegalArgumentException("Une écriture appartient à un autre événement");
            }
            somme = Math.addExact(somme, e.montantSigne());
        }
        if (somme != 0) {
            throw new IllegalArgumentException("Événement déséquilibré : débits et crédits diffèrent de " + somme);
        }
    }

    /** Paiement confirmé que la plateforme ne peut pas honorer : il devient un avoir (règle 3.3). */
    public static EvenementComptable creditAvoir(String cle, String apprenantId, long montantXaf, Instant maintenant) {
        return deuxLignes(cle, Comptes.ENCAISSEMENT, Comptes.avoir(apprenantId), montantXaf, maintenant);
    }

    /** L'avoir paie une partie d'un achat : il diminue, la vente augmente d'autant (règle 3.3). */
    public static EvenementComptable usageAvoir(String cle, String apprenantId, long montantXaf, Instant maintenant) {
        return deuxLignes(cle, Comptes.avoir(apprenantId), Comptes.VENTES_A_REPARTIR, montantXaf, maintenant);
    }

    /** L'avoir utilisé pour un achat remboursé revient à l'apprenant : le contraire de {@link #usageAvoir}. */
    public static EvenementComptable restitutionAvoir(String cle, String apprenantId, long montantXaf,
            Instant maintenant) {
        return deuxLignes(cle, Comptes.VENTES_A_REPARTIR, Comptes.avoir(apprenantId), montantXaf, maintenant);
    }

    /**
     * Séquestre libéré par le Kernel : il a versé la part du vendeur et la commission dans leurs portefeuilles.
     * Le registre ne déplace aucun argent, il constate. Prix = part vendeur + part plateforme (aucun franc ne
     * disparaît, modèle 4.1 sans frais ni partenaires). La part plateforme peut être nulle (commission 0 %).
     */
    public static EvenementComptable venteLiberee(String cle, String vendeurId, long partVendeurXaf,
            long partPlateformeXaf, Instant maintenant) {
        if (partVendeurXaf <= 0 || partPlateformeXaf < 0) {
            throw new IllegalArgumentException("Parts invalides : vendeur " + partVendeurXaf
                    + ", plateforme " + partPlateformeXaf);
        }
        long prix = Math.addExact(partVendeurXaf, partPlateformeXaf);
        List<Ecriture> lignes = new ArrayList<>();
        lignes.add(new Ecriture(UUID.randomUUID(), cle, 1, Comptes.SEQUESTRE_LIBERE, Sens.DEBIT, prix, maintenant, null));
        lignes.add(new Ecriture(UUID.randomUUID(), cle, 2, Comptes.revenuVendeur(vendeurId), Sens.CREDIT,
                partVendeurXaf, maintenant, null));
        if (partPlateformeXaf > 0) {
            lignes.add(new Ecriture(UUID.randomUUID(), cle, 3, Comptes.COMMISSION_PLATEFORME, Sens.CREDIT,
                    partPlateformeXaf, maintenant, null));
        }
        return new EvenementComptable(cle, lignes);
    }

    /** Correction : mêmes montants, sens opposés, sous une nouvelle clé. Rien n'est effacé. */
    public EvenementComptable inverse(String nouvelleCle, Instant maintenant) {
        List<Ecriture> inverses = new ArrayList<>();
        for (Ecriture e : ecritures) {
            inverses.add(new Ecriture(UUID.randomUUID(), nouvelleCle, e.ligne(), e.compte(),
                    e.sens() == Sens.DEBIT ? Sens.CREDIT : Sens.DEBIT, e.montantXaf(), maintenant, e.id()));
        }
        return new EvenementComptable(nouvelleCle, inverses);
    }

    private static EvenementComptable deuxLignes(String cle, String compteDebite, String compteCredite,
            long montantXaf, Instant maintenant) {
        return new EvenementComptable(cle, List.of(
                new Ecriture(UUID.randomUUID(), cle, 1, compteDebite, Sens.DEBIT, montantXaf, maintenant, null),
                new Ecriture(UUID.randomUUID(), cle, 2, compteCredite, Sens.CREDIT, montantXaf, maintenant, null)));
    }
}
