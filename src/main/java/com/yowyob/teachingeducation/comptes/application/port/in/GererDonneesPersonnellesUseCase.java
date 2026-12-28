package com.yowyob.teachingeducation.comptes.application.port.in;

import com.yowyob.teachingeducation.comptes.domain.Consentement;
import com.yowyob.teachingeducation.comptes.domain.DocumentConsentement;
import com.yowyob.teachingeducation.comptes.domain.PolitiqueConfidentialite;
import com.yowyob.teachingeducation.comptes.domain.SuppressionCompte;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import reactor.core.publisher.Mono;

/**
 * CU02 « Gérer ses données personnelles » (contrat docs/contrats/comptes.yaml). Tout cas agit sur
 * l'utilisateur connecté, jamais sur un identifiant reçu : aucun paramètre ne désigne
 * l'utilisateur. Réservé aux comptes publics : un compte campus reçoit 403 COMPTE_CAMPUS.
 */
public interface GererDonneesPersonnellesUseCase {

    /** Mes données et l'état de mon consentement à la politique en vigueur. */
    Mono<MonCompte> consulter();

    /**
     * Accepte la politique en vigueur. Idempotent pour une même version ; 409 POLITIQUE_PERIMEE si
     * la version acceptée n'est plus celle en vigueur.
     */
    Mono<ConsentementEnregistre> consentir(ConsentirCommande commande);

    /** Historique de mes consentements, plus récents d'abord. */
    Mono<PageReponse<Consentement>> consentements(PageDemandee page);

    /**
     * CU02 3a / 3a1. 400 CONFIRMATION_INVALIDE si la confirmation n'est pas exactement SUPPRIMER.
     * Effectuée tout de suite, ou différée si un versement est en cours ; une seconde demande rend
     * la demande différée existante.
     */
    Mono<SuppressionCompte> supprimer(SupprimerCommande commande);

    /** Ma demande de suppression différée ; 404 s'il n'y en a pas. */
    Mono<SuppressionCompte> suppression();

    record ConsentirCommande(DocumentConsentement document, String version) {
    }

    /** @param cree faux si le consentement existait déjà pour cette version (rien n'a été créé) */
    record ConsentementEnregistre(Consentement consentement, boolean cree) {
    }

    record SupprimerCommande(String confirmation) {
    }

    /**
     * @param email               lu dans le jeton ; la source reste le Kernel
     * @param dernierConsentement dernier consentement à la politique, quelle que soit sa version
     * @param suppression         demande de suppression différée, s'il en existe une
     */
    record MonCompte(String id, String email, String nomUtilisateur, PolitiqueConfidentialite politiqueEnVigueur,
            Consentement dernierConsentement, boolean consentementRequis, SuppressionCompte suppression) {
    }
}
