package com.yowyob.teachingeducation.vente.application.port.out;

import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.vente.domain.Commande;
import com.yowyob.teachingeducation.vente.domain.EtatCommande;
import com.yowyob.teachingeducation.vente.domain.SituationAcheteur;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Commandes et réservations d'unités. Les lectures d'API filtrent sur l'acheteur ; les variantes
 * sans acheteur sont réservées aux traitements internes (rapprochement, expiration).
 */
public interface CommandeRepositoryPort {

    /** {@code false} si une commande existe déjà pour ce devis (validation rejouée). */
    Mono<Boolean> inserer(Commande commande);

    Mono<Commande> trouver(UUID commandeId, String acheteurId);

    /** Lecture interne, sans contrôle de l'acheteur. */
    Mono<Commande> trouver(UUID commandeId);

    Mono<Commande> parDevis(UUID devisId, String acheteurId);

    Flux<Commande> page(String acheteurId, PageDemandee page);

    Mono<Long> compter(String acheteurId);

    /** Transition conditionnelle : {@code true} seulement si la commande était encore dans l'état attendu. */
    Mono<Boolean> changerEtat(Commande nouvelle, EtatCommande attendu);

    /** Commandes en attente dont l'échéance est passée. */
    Flux<Commande> perimees(Instant maintenant, int lot);

    /** Unités et montant payé de l'acheteur sur ce cours, d'après ses commandes payées. */
    Mono<SituationAcheteur> situation(String acheteurId, UUID coursId);

    /** L'acheteur détient-il, par une autre commande payée, l'une de ces unités ? */
    Mono<Boolean> detientUneDe(String acheteurId, Set<UUID> unites, UUID saufCommande);

    /**
     * Réserve les unités pour la durée du paiement (CU28, 3d). Échoue en 409
     * {@code UNITE_DEJA_RESERVEE} si une autre commande en cours de l'acheteur les réserve déjà.
     */
    Mono<Void> reserver(String acheteurId, Set<UUID> unites, UUID commandeId);

    Mono<Void> liberer(UUID commandeId);
}
