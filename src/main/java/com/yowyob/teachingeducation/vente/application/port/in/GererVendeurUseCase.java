package com.yowyob.teachingeducation.vente.application.port.in;

import com.yowyob.teachingeducation.vente.domain.CompteVendeur;
import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * Où le vendeur encaisse (docs/kernel/sequestre.md, « Vendeur sans portefeuille »). L'organisation
 * n'est jamais choisie librement : celle de l'institution du cours, ou, pour un formateur indépendant,
 * celle du jeton de sa session, retenue à son premier prix. Port d'entrée aussi pour le catalogue (M6).
 */
public interface GererVendeurUseCase {

    /** Organisation retenue pour le formateur indépendant connecté ; 404 s'il n'a encore fixé aucun prix. */
    Mono<CompteVendeur> monCompte();

    /**
     * Le vendeur peut-il encaisser un cours ? Son organisation (institution, ou organisation retenue du
     * formateur indépendant si {@code institutionId} est nul) a-t-elle un portefeuille Yowyob ? À appeler
     * par M6 avant de publier un cours public payant.
     */
    Mono<Boolean> peutVendre(String vendeurId, UUID institutionId);

    /** Formateur indépendant. */
    default Mono<Boolean> peutVendre(String vendeurId) {
        return peutVendre(vendeurId, null);
    }
}
