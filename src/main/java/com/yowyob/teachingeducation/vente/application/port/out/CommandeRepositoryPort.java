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

    /**
     * Réserve les cours de la commande pour la durée du paiement (CU28, 3d) : un acheteur n'a qu'une
     * commande en attente par cours. Sans cette règle, plusieurs commandes créées avant d'en payer
     * une seule seraient toutes calculées sur les mêmes achats passés, et leur total dépasserait le
     * prix du cours complet. Échoue en 409 {@code COMMANDE_EN_COURS}.
     */
    Mono<Void> reserver(String acheteurId, Set<UUID> cours, UUID commandeId);

    Mono<Void> liberer(UUID commandeId);

    /**
     * Verrou de l'acheteur pour la fin de la transaction en cours ({@code pg_advisory_xact_lock}) :
     * sérialise ses vérifications avant libération, pour que deux séquestres en doublon ne soient
     * jamais libérés tous les deux.
     */
    Mono<Void> verrouiller(String acheteurId);

    /**
     * Autres commandes de l'acheteur dont le séquestre est libéré ou en cours de libération : ce
     * qu'il possède déjà « par un autre achat » (vérification avant libération).
     */
    Flux<Commande> achatsRetenus(String acheteurId, UUID commandeExclue);
}
