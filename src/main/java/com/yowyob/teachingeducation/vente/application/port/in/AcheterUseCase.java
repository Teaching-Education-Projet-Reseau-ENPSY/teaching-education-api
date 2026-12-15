package com.yowyob.teachingeducation.vente.application.port.in;

import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import com.yowyob.teachingeducation.vente.domain.Commande;
import com.yowyob.teachingeducation.vente.domain.DevisAchat;
import com.yowyob.teachingeducation.vente.domain.Facture;
import com.yowyob.teachingeducation.vente.domain.SituationAcheteur;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import reactor.core.publisher.Mono;

/** Achat d'unités, de sections ou de cours complets (CU28, CU29, CU30). */
public interface AcheterUseCase {

    /** Calcule le prix dégressif du panier et le garantit 15 minutes (CU28 étape 2). */
    Mono<DevisAchat> etablirDevis(EtablirDevisCommande commande);

    Mono<DevisAchat> consulterDevis(UUID devisId);

    /**
     * Valide un devis (CU28 étape 3) : contrôle du prix garanti et des droits, réservation des
     * unités, déduction de l'avoir. Rejouer la validation du même devis renvoie la même commande.
     */
    Mono<CommandePassee> passerCommande(UUID devisId);

    Mono<Commande> consulterCommande(UUID commandeId);

    Mono<PageReponse<Commande>> mesCommandes(PageDemandee page);

    /** Facture d'une commande payée. */
    Mono<Facture> facture(UUID commandeId);

    /** Ce que l'apprenant détient d'un cours et le prix du passage au cours complet. */
    Mono<MaSituation> situation(UUID coursId);

    /** Solde de l'avoir de l'apprenant, déductible de ses prochaines commandes. */
    Mono<Long> soldeAvoir();

    /**
     * @param uniteIds     unités demandées (une section = ses unités, choisies par le frontend)
     * @param coursComplet vrai pour acheter tout ce qui n'est pas encore détenu (CU30) ; uniteIds est
     *                     alors ignoré
     */
    record Article(UUID coursId, Set<UUID> uniteIds, boolean coursComplet) {
    }

    record EtablirDevisCommande(List<Article> articles) {
    }

    record CommandePassee(Commande commande, boolean creee) {
    }

    /**
     * @param complement prix du passage au cours complet ; nul si l'offre est absente
     */
    record MaSituation(SituationAcheteur situation, Long complement, boolean coursCompletDetenu) {
    }
}
