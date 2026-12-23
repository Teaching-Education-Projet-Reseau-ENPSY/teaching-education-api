package com.yowyob.teachingeducation.comptes.application.service;

import com.yowyob.teachingeducation.comptes.application.port.in.TraiterSuppressionsUseCase;
import com.yowyob.teachingeducation.comptes.application.port.out.SuppressionRepositoryPort;
import com.yowyob.teachingeducation.comptes.application.port.out.VersementsEnCoursPort;
import com.yowyob.teachingeducation.comptes.domain.Horodatage;
import com.yowyob.teachingeducation.comptes.domain.SuppressionCompte;
import com.yowyob.teachingeducation.shared.evenement.EvenementAPublier;
import com.yowyob.teachingeducation.shared.evenement.PublicationEvenements;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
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
    private final Set<String> supprimes = ConcurrentHashMap.newKeySet();
    private final Map<String, Instant> nonSupprimesJusquA = new ConcurrentHashMap<>();

    public SuppressionsService(SuppressionRepositoryPort suppressions, VersementsEnCoursPort versements,
            PublicationEvenements evenements, ReactiveTransactionManager transactions) {
        this.suppressions = suppressions;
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
        }).as(transaction::transactional).doOnSuccess(s -> nonSupprimesJusquA.remove(utilisateurId));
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
        Instant jusqua = nonSupprimesJusquA.get(utilisateurId);
        if (jusqua != null && Instant.now().isBefore(jusqua)) {
            return Mono.just(false);
        }
        return suppressions.estEffectuee(utilisateurId).doOnNext(supprime -> {
            if (supprime) {
                supprimes.add(utilisateurId);
                nonSupprimesJusquA.remove(utilisateurId);
            } else {
                nonSupprimesJusquA.put(utilisateurId, Instant.now().plus(DUREE_NON_SUPPRIME));
            }
        });
    }

    private Mono<Boolean> effectuerDifferee(String utilisateurId) {
        return Mono.defer(() -> {
            Instant maintenant = Horodatage.maintenant();
            return suppressions.marquerEffectuee(utilisateurId, maintenant)
                    .flatMap(fait -> fait ? publier(utilisateurId, maintenant).thenReturn(true) : Mono.just(false));
        }).as(transaction::transactional).doOnSuccess(f -> nonSupprimesJusquA.remove(utilisateurId));
    }

    private Mono<Boolean> publier(String utilisateurId, Instant supprimeLe) {
        return evenements.publier(EvenementAPublier.de(TYPE_EVENEMENT, "compte-supprime:" + utilisateurId, null,
                new CompteSupprime(utilisateurId, supprimeLe)));
    }
}
