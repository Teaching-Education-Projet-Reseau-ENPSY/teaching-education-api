package com.yowyob.teachingeducation.vente.adapter.out.kernel;

import com.yowyob.teachingeducation.vente.application.port.out.PrestatairePaiementPort;
import com.yowyob.teachingeducation.vente.domain.EtatPrestataire;
import com.yowyob.teachingeducation.vente.domain.Paiement;
import com.yowyob.teachingeducation.vente.domain.ResultatPrestataire;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * Prestataire SIMULÉ, pour le développement, les tests et le « paiement de test » du jalon
 * ({@code teaching.vente.mode-paiement=SIMULE}). Aucun argent ne circule. Jamais en production.
 *
 * <p>Le numéro saisi choisit le scénario :
 * <ul>
 *   <li>{@code 600000000} : l'apprenant refuse (paiement échoué) ;</li>
 *   <li>{@code 600000001} : le prestataire ne répond jamais (paiement inconnu, puis rapproché) ;</li>
 *   <li>{@code 600000002} : débit incohérent (montant différent : anomalie, aucun droit) ;</li>
 *   <li>tout autre numéro : débit confirmé du montant exact.</li>
 * </ul>
 */
@Component
@ConditionalOnProperty(prefix = "teaching.vente", name = "mode-paiement", havingValue = "SIMULE")
class PaiementSimule implements PrestatairePaiementPort {

    static final String REFUS = "600000000";
    static final String SANS_NOUVELLE = "600000001";
    static final String INCOHERENT = "600000002";

    private static final Logger JOURNAL = LoggerFactory.getLogger(PaiementSimule.class);

    PaiementSimule() {
        JOURNAL.warn("Module vente : prestataire de paiement SIMULÉ. Ne jamais l'utiliser en production "
                + "(teaching.vente.mode-paiement=KERNEL).");
    }

    @Override
    public Mono<String> creerSession(Paiement paiement, String libelle) {
        return Mono.just("simulation-" + paiement.cleIdempotence());
    }

    @Override
    public Mono<Void> demanderDebit(Paiement paiement) {
        return Mono.empty();
    }

    @Override
    public Mono<ResultatPrestataire> consulter(Paiement paiement) {
        String numero = paiement.numero() == null ? "" : paiement.numero();
        return Mono.just(switch (numero) {
            case REFUS -> new ResultatPrestataire(EtatPrestataire.ECHOUE, null, null, paiement.cleIdempotence());
            case SANS_NOUVELLE -> ResultatPrestataire.enCours();
            case INCOHERENT -> new ResultatPrestataire(EtatPrestataire.CONFIRME, paiement.montant() + 1,
                    paiement.devise(), paiement.cleIdempotence());
            default -> new ResultatPrestataire(EtatPrestataire.CONFIRME, paiement.montant(), paiement.devise(),
                    paiement.cleIdempotence());
        });
    }
}
