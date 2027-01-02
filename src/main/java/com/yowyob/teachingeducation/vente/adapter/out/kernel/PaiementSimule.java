package com.yowyob.teachingeducation.vente.adapter.out.kernel;

import com.yowyob.teachingeducation.vente.application.port.out.PrestatairePaiementPort;
import com.yowyob.teachingeducation.vente.domain.DefiPaiement;
import com.yowyob.teachingeducation.vente.domain.Paiement;
import com.yowyob.teachingeducation.vente.domain.Sequestre;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * Séquestre SIMULÉ, au même format que le Kernel (code, séquestre, libération, remboursement), pour
 * le développement et la démonstration tant que Yowyob n'a pas fourni le compte de service
 * ({@code teaching.vente.mode-paiement=SIMULE}). Aucun argent ne circule. Jamais en production.
 *
 * <p>Le code saisi choisit le scénario :
 * <ul>
 *   <li>{@value #CODE_REFUSE} : code refusé (rien n'est bloqué) ;</li>
 *   <li>{@value #SOLDE_INSUFFISANT} : solde insuffisant (rien n'est bloqué) ;</li>
 *   <li>{@value #REPONSE_PERDUE} : le séquestre est créé mais la réponse se perd (relecture) ;</li>
 *   <li>{@value #PANNE} : le Kernel tombe avant de créer le séquestre ; l'erreur est incertaine,
 *       le paiement reste en cours (409 PAIEMENT_A_VERIFIER) et la tâche de rattrapage l'abandonne
 *       après le délai ({@code teaching.vente.delai-rattrapage}), n'ayant trouvé aucun séquestre ;</li>
 *   <li>tout autre code : séquestre tenu.</li>
 * </ul>
 * L'organisation {@value #ORGANISATION_SANS_PORTEFEUILLE} n'a pas de portefeuille. Les séquestres
 * sont gardés en mémoire : ils disparaissent au redémarrage.
 */
@Component
@ConditionalOnProperty(prefix = "teaching.vente", name = "mode-paiement", havingValue = "SIMULE")
class PaiementSimule implements PrestatairePaiementPort {

    static final String CODE_REFUSE = "000000";
    static final String SOLDE_INSUFFISANT = "111111";
    static final String REPONSE_PERDUE = "222222";
    static final String PANNE = "333333";
    static final String ORGANISATION_SANS_PORTEFEUILLE = "sans-portefeuille";

    private static final Logger JOURNAL = LoggerFactory.getLogger(PaiementSimule.class);

    /** Séquestres par commande (sujet). */
    private final Map<UUID, Sequestre> parCommande = new ConcurrentHashMap<>();
    private final Map<String, UUID> commandeDe = new ConcurrentHashMap<>();

    PaiementSimule() {
        JOURNAL.warn("Module vente : séquestre SIMULÉ. Ne jamais l'utiliser en production "
                + "(teaching.vente.mode-paiement=KERNEL).");
    }

    @Override
    public Mono<String> portefeuilleAcheteur(String jetonAcheteur) {
        return Mono.just("portefeuille-acheteur-simule");
    }

    @Override
    public Mono<String> portefeuilleOrganisation(String organisationId) {
        return ORGANISATION_SANS_PORTEFEUILLE.equals(organisationId) ? Mono.empty()
                : Mono.just("portefeuille-simule-" + organisationId);
    }

    @Override
    public Mono<DefiPaiement> demanderCode(Paiement paiement, String jetonAcheteur) {
        return Mono.just(new DefiPaiement("defi-simule-" + UUID.randomUUID(), 300L,
                "Kernel simulé : tout code convient (" + CODE_REFUSE + " refusé, " + SOLDE_INSUFFISANT
                        + " solde insuffisant, " + REPONSE_PERDUE + " réponse perdue, " + PANNE + " panne)"));
    }

    @Override
    public Mono<Sequestre> creerSequestre(Paiement paiement, String jetonDefi, String code, String jetonAcheteur) {
        return Mono.defer(() -> switch (code) {
            case CODE_REFUSE -> Mono.error(new EchecPrestataire(true, Paiement.CODE_REFUSE, "Code refusé.", null));
            case SOLDE_INSUFFISANT -> Mono.error(new EchecPrestataire(true, Paiement.SOLDE_INSUFFISANT,
                    "Solde insuffisant.", null));
            case PANNE -> Mono.error(new EchecPrestataire(false, null, "Kernel injoignable (simulé).", null));
            case REPONSE_PERDUE -> {
                creer(paiement);
                yield Mono.error(new EchecPrestataire(false, null, "Réponse perdue (simulé).", null));
            }
            default -> Mono.just(creer(paiement));
        });
    }

    private Sequestre creer(Paiement paiement) {
        return parCommande.computeIfAbsent(paiement.commandeId(), c -> {
            Sequestre s = new Sequestre("sequestre-simule-" + UUID.randomUUID(), Sequestre.Statut.TENU, "HELD",
                    paiement.montant(), paiement.parts().partVendeur(), paiement.parts().partPlateforme());
            commandeDe.put(s.id(), c);
            return s;
        });
    }

    @Override
    public Mono<Sequestre> sequestreDe(UUID commandeId) {
        return Mono.justOrEmpty(parCommande.get(commandeId));
    }

    @Override
    public Mono<Sequestre> sequestre(String sequestreId) {
        UUID commande = commandeDe.get(sequestreId);
        return commande == null ? Mono.error(new IllegalStateException("Séquestre " + sequestreId + " inconnu."))
                : Mono.just(parCommande.get(commande));
    }

    @Override
    public Mono<Sequestre> liberer(String sequestreId) {
        return changer(sequestreId, Sequestre.Statut.LIBERE);
    }

    @Override
    public Mono<Sequestre> rembourser(String sequestreId, String motif) {
        return changer(sequestreId, Sequestre.Statut.REMBOURSE);
    }

    @Override
    public Mono<Sequestre> geler(String sequestreId, String motif) {
        return changer(sequestreId, Sequestre.Statut.GELE);
    }

    /** Comme le Kernel : un séquestre libéré ou remboursé ne change plus (409). */
    private Mono<Sequestre> changer(String sequestreId, Sequestre.Statut cible) {
        return sequestre(sequestreId).flatMap(s -> {
            if (s.statut() == cible) {
                return Mono.just(s);
            }
            if (s.statut() == Sequestre.Statut.LIBERE || s.statut() == Sequestre.Statut.REMBOURSE) {
                return Mono.error(new EchecPrestataire(true, null, "Séquestre déjà " + s.statut() + ".", null));
            }
            Sequestre nouveau = new Sequestre(s.id(), cible, cible.name(), s.montant(), s.partVendeur(),
                    s.partPlateforme());
            parCommande.put(commandeDe.get(sequestreId), nouveau);
            return Mono.just(nouveau);
        });
    }
}
