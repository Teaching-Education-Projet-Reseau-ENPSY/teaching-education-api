package com.yowyob.teachingeducation.comptes.application.service;

import com.yowyob.teachingeducation.comptes.application.port.in.TraiterExportsUseCase;
import com.yowyob.teachingeducation.comptes.application.port.in.TraiterSuppressionsUseCase;
import com.yowyob.teachingeducation.comptes.application.port.out.SuppressionRepositoryPort;
import com.yowyob.teachingeducation.comptes.application.port.out.VersementsEnCoursPort;
import com.yowyob.teachingeducation.comptes.domain.Horodatage;
import com.yowyob.teachingeducation.comptes.domain.SuppressionCompte;
import com.yowyob.teachingeducation.shared.evenement.EvenementAPublier;
import com.yowyob.teachingeducation.shared.evenement.PublicationEvenements;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.ReactiveTransactionManager;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Mono;

/**
 * Exécution des suppressions. L'état EFFECTUEE et l'événement comptes.compte.supprime sont écrits
 * dans la même transaction (TransactionalOperator : la reprise appelle effectuerDifferee depuis la
 * même classe, où @Transactional serait sans effet).
 *
 * <p>Le module ne stocke aucune donnée personnelle hors de l'identifiant Kernel (sub) et des dates :
 * cet identifiant est conservé, car il sert à refuser les jetons du compte supprimé.
 *
 * <p>Une fois la suppression effectuée, les archives d'export du compte sont supprimées, hors de la
 * transaction : un échec n'annule pas la suppression, et la tâche de nettoyage retire de toute façon
 * ces archives à leur échéance.
 */
@Service
public class SuppressionsService implements TraiterSuppressionsUseCase {

    static final String TYPE_EVENEMENT = "comptes.compte.supprime";
    private static final int LOT = 100;
    /** Une suppression est définitive : seul le « non supprimé » expire du cache. */
    private static final Duration DUREE_NON_SUPPRIME = Duration.ofSeconds(30);
    private static final Logger JOURNAL = LoggerFactory.getLogger(SuppressionsService.class);

    private final SuppressionRepositoryPort suppressions;
    private final VersementsEnCoursPort versements;
    private final PublicationEvenements evenements;
    private final TransactionalOperator transaction;
    private final TraiterExportsUseCase exports;
    private final Set<String> supprimes = ConcurrentHashMap.newKeySet();
    private final CacheNonSupprimes nonSupprimes = new CacheNonSupprimes(DUREE_NON_SUPPRIME);

    public SuppressionsService(SuppressionRepositoryPort suppressions, VersementsEnCoursPort versements,
            PublicationEvenements evenements, ReactiveTransactionManager transactions, TraiterExportsUseCase exports) {
        this.suppressions = suppressions;
        this.exports = exports;
        this.versements = versements;
        this.evenements = evenements;
        this.transaction = TransactionalOperator.create(transactions);
    }

    @Override
    public Mono<SuppressionCompte> effectuer(String utilisateurId) {
        return Mono.defer(() -> {
            SuppressionCompte faite = SuppressionCompte.effectuee(utilisateurId, Horodatage.maintenant());
            return suppressions.inserer(faite)
                    .flatMap(cree -> cree
                            ? publier(utilisateurId, faite.effectueeLe()).thenReturn(faite)
                            : suppressions.trouver(utilisateurId));
        }).as(transaction::transactional).doOnSuccess(s -> nonSupprimes.oublier(utilisateurId))
                .flatMap(s -> s.estEffectuee() ? purgerExports(utilisateurId).thenReturn(s) : Mono.just(s));
    }

    @Override
    public Mono<Long> reprendreDifferees() {
        return suppressions.differees(LOT)
                .concatMap(u -> versements.enCours(u)
                        .flatMap(enCours -> enCours ? Mono.just(false) : effectuerDifferee(u))
                        .onErrorResume(e -> {
                            JOURNAL.warn("Reprise d'une suppression différée en échec : {}", e.toString());
                            return Mono.just(false);
                        }))
                .filter(Boolean::booleanValue)
                .count();
    }

    @Override
    public Mono<Boolean> estSupprime(String utilisateurId) {
        if (supprimes.contains(utilisateurId)) {
            return Mono.just(true);
        }
        if (nonSupprimes.contient(utilisateurId)) {
            return Mono.just(false);
        }
        return suppressions.estEffectuee(utilisateurId).doOnNext(supprime -> {
            if (supprime) {
                supprimes.add(utilisateurId);
                nonSupprimes.oublier(utilisateurId);
            } else {
                nonSupprimes.retenir(utilisateurId);
            }
        });
    }

    private Mono<Boolean> effectuerDifferee(String utilisateurId) {
        return Mono.defer(() -> {
            Instant maintenant = Horodatage.maintenant();
            return suppressions.marquerEffectuee(utilisateurId, maintenant)
                    .flatMap(fait -> fait ? publier(utilisateurId, maintenant).thenReturn(true) : Mono.just(false));
        }).as(transaction::transactional).doOnSuccess(f -> nonSupprimes.oublier(utilisateurId))
                .flatMap(fait -> fait ? purgerExports(utilisateurId).thenReturn(true) : Mono.just(false));
    }

    private Mono<Long> purgerExports(String utilisateurId) {
        return exports.purger(utilisateurId).onErrorResume(e -> {
            JOURNAL.warn("Archives d'export d'un compte supprimé non purgées : {}", e.toString());
            return Mono.just(0L);
        });
    }

    private Mono<Boolean> publier(String utilisateurId, Instant supprimeLe) {
        return evenements.publier(EvenementAPublier.de(TYPE_EVENEMENT, "compte-supprime:" + utilisateurId, null,
                new CompteSupprime(utilisateurId, supprimeLe)));
    }
}
