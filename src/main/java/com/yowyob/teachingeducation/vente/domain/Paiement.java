package com.yowyob.teachingeducation.vente.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * Tentative de paiement d'une commande (cahier de conception, figure 2.12 ; CU10).
 *
 * <p>Créé avec une clé d'idempotence déterministe, transmise au prestataire : rejouer la demande
 * ne crée pas un second débit. Il n'est confirmé qu'une seule fois, après vérification de l'état, du
 * montant, de la devise et de la référence ; un paiement confirmé est définitif.
 *
 * @param numero      numéro Mobile Money (9 chiffres), effacé à la suppression du compte
 * @param sessionId      identifiant de la session de paiement chez le prestataire, nul tant qu'elle
 *                       n'est pas créée
 * @param debitDemandeLe instant où la demande de débit a été acceptée par le prestataire, nul avant
 */
public record Paiement(UUID id, UUID commandeId, String acheteurId, Operateur operateur, String numero, long montant,
        String devise, EtatPaiement etat, String cleIdempotence, String sessionId, Instant debitDemandeLe,
        Instant creeLe, Instant confirmeLe) {

    public static final String DEVISE = "XAF";

    public Paiement {
        if (id == null || commandeId == null || acheteurId == null || operateur == null || devise == null
                || etat == null || cleIdempotence == null || creeLe == null) {
            throw new IllegalArgumentException("Paiement incomplet.");
        }
        if (montant < 0) {
            throw new IllegalArgumentException("Le montant d'un paiement ne peut pas être négatif.");
        }
    }

    /** Clé d'idempotence déterministe : une seule demande de débit par commande. */
    public static String cle(UUID commandeId) {
        return "commande-" + commandeId;
    }

    /** Paiement Mobile Money de ce qui reste à payer sur la commande. */
    public static Paiement initier(Commande commande, Operateur operateur, String numero, Instant le) {
        if (operateur == null || !operateur.estMobileMoney()) {
            throw new IllegalArgumentException("Choisissez MTN ou Orange Money.");
        }
        if (commande.etat() != EtatCommande.EN_ATTENTE) {
            throw new TransitionInterditeException("Seule une commande en attente peut être payée.");
        }
        if (commande.montantAPayer() <= 0) {
            throw new TransitionInterditeException("Cette commande est entièrement couverte par votre avoir.");
        }
        return new Paiement(UUID.randomUUID(), commande.id(), commande.acheteurId(), operateur,
                NumeroMobileMoney.normaliser(numero), commande.montantAPayer(), DEVISE, EtatPaiement.INITIE,
                cle(commande.id()), null, null, le, null);
    }

    /** Commande entièrement couverte par l'avoir : réglée sans prestataire, confirmée d'emblée. */
    public static Paiement parAvoir(Commande commande, Instant le) {
        if (commande.montantAPayer() != 0) {
            throw new IllegalArgumentException("L'avoir ne couvre pas toute la commande.");
        }
        return new Paiement(UUID.randomUUID(), commande.id(), commande.acheteurId(), Operateur.AVOIR, null, 0, DEVISE,
                EtatPaiement.CONFIRME, cle(commande.id()), null, null, le, le);
    }

    public boolean estDe(String utilisateurId) {
        return acheteurId.equals(utilisateurId);
    }

    public Paiement avecSession(String session) {
        return new Paiement(id, commandeId, acheteurId, operateur, numero, montant, devise, etat, cleIdempotence,
                session, debitDemandeLe, creeLe, confirmeLe);
    }

    public Paiement avecDebitDemande(Instant le) {
        return new Paiement(id, commandeId, acheteurId, operateur, numero, montant, devise, etat, cleIdempotence,
                sessionId, le, creeLe, confirmeLe);
    }

    /** Même opérateur et même numéro que ceux de la demande (numéro normalisé). */
    public boolean memeMoyen(Operateur autreOperateur, String autreNumero) {
        try {
            return operateur == autreOperateur && numero != null
                    && numero.equals(NumeroMobileMoney.normaliser(autreNumero));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /** Débit incohérent : sorti du rapprochement automatique, à examiner par un administrateur. */
    public Paiement anomalie() {
        exigerEnCours("en anomalie");
        return vers(EtatPaiement.ANOMALIE, null);
    }

    public Paiement confirme(Instant le) {
        exigerEnCours("confirmé");
        return vers(EtatPaiement.CONFIRME, le);
    }

    public Paiement echoue() {
        exigerEnCours("échoué");
        return vers(EtatPaiement.ECHOUE, null);
    }

    public Paiement inconnu() {
        if (etat != EtatPaiement.INITIE) {
            throw new TransitionInterditeException("Seul un paiement initié peut devenir inconnu.");
        }
        return vers(EtatPaiement.INCONNU, null);
    }

    private Paiement vers(EtatPaiement cible, Instant le) {
        return new Paiement(id, commandeId, acheteurId, operateur, numero, montant, devise, cible, cleIdempotence,
                sessionId, debitDemandeLe, creeLe, le);
    }

    private void exigerEnCours(String cible) {
        if (!etat.estEnCours()) {
            throw new TransitionInterditeException("Un paiement " + etat + " ne peut pas être " + cible + ".");
        }
    }
}
