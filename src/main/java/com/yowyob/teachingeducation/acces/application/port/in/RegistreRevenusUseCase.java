package com.yowyob.teachingeducation.acces.application.port.in;

import java.time.Instant;
import reactor.core.publisher.Mono;

/**
 * Registre des revenus (K39). Depuis la décision du 25/12, le Kernel verse lui-même les parts à la
 * libération d'un séquestre : le registre constate, il ne déplace aucun argent. Il sert aux relevés
 * (chiffre d'affaires par vendeur, commissions de la plateforme).
 */
public interface RegistreRevenusUseCase {

    /**
     * Séquestre libéré : enregistre le prix, la part du vendeur, la part de la plateforme. Idempotent
     * (clé {@code vente-liberee:<sequestreId>}). Refuse si prix != part vendeur + part plateforme.
     */
    Mono<Void> constaterLiberation(String sequestreId, String vendeurId, long montantXaf, long partVendeurXaf,
            long partPlateformeXaf);

    /**
     * Séquestre remboursé : s'il avait été libéré (cas anormal, le Kernel refuse de rembourser après la
     * libération), la vente est annulée par des écritures inverses. Sinon rien à faire : un séquestre
     * remboursé avant libération n'a jamais été un revenu. Idempotent.
     */
    Mono<Void> annulerVente(String sequestreId);

    /** Chiffre d'affaires du vendeur entre {@code du} (inclus) et {@code au} (exclu) ; bornes nulles = sans limite. */
    Mono<Long> chiffreAffaires(String vendeurId, Instant du, Instant au);

    /** Commissions de la plateforme sur la période. */
    Mono<Long> commissions(Instant du, Instant au);
}
