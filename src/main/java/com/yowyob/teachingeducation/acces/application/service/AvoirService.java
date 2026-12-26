package com.yowyob.teachingeducation.acces.application.service;

import com.yowyob.teachingeducation.acces.application.port.in.GererAvoirUseCase;
import com.yowyob.teachingeducation.acces.application.port.out.RegistreRepositoryPort;
import com.yowyob.teachingeducation.acces.domain.AvoirInsuffisantException;
import com.yowyob.teachingeducation.acces.domain.Comptes;
import com.yowyob.teachingeducation.acces.domain.EvenementComptable;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import java.time.Clock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Avoirs (règle 3.3), tenus dans le registre en partie double. */
@Service
public class AvoirService implements GererAvoirUseCase {

    private final RegistreRepositoryPort registre;
    private final Clock horloge;

    public AvoirService(RegistreRepositoryPort registre, Clock horloge) {
        this.registre = registre;
        this.horloge = horloge;
    }

    @Override
    @Transactional
    public Mono<Void> crediter(String apprenantId, String paiementId, long montantXaf) {
        if (montantXaf <= 0) {
            return Mono.error(new IllegalArgumentException("Le montant d'un avoir est strictement positif"));
        }
        EvenementComptable evenement = EvenementComptable.creditAvoir(
                "avoir-credit:" + paiementId, apprenantId, montantXaf, horloge.instant());
        return registre.ajouter(evenement).then();
    }

    @Override
    @Transactional
    public Mono<Void> debiter(String apprenantId, String paiementId, long montantXaf) {
        if (montantXaf <= 0) {
            return Mono.error(new IllegalArgumentException("Le montant d'un avoir est strictement positif"));
        }
        String cle = "avoir-debit:" + paiementId;
        String compte = Comptes.avoir(apprenantId);
        return registre.verrouiller(compte)
                .then(registre.existe(cle))
                .flatMap(dejaFait -> dejaFait
                        ? Mono.<Void>empty()
                        : registre.solde(compte).flatMap(solde -> solde < montantXaf
                                ? Mono.<Void>error(new AvoirInsuffisantException(apprenantId, montantXaf, solde))
                                : registre.ajouter(EvenementComptable.usageAvoir(
                                        cle, apprenantId, montantXaf, horloge.instant())).then()));
    }

    @Override
    @Transactional
    public Mono<Void> restituer(String apprenantId, String paiementId, long montantXaf) {
        if (montantXaf <= 0) {
            return Mono.error(new IllegalArgumentException("Le montant d'un avoir est strictement positif"));
        }
        String cle = "avoir-restitution:" + paiementId;
        String compte = Comptes.avoir(apprenantId);
        return registre.verrouiller(compte)
                .then(Mono.zip(registre.existe("avoir-debit:" + paiementId), registre.existe(cle)))
                .flatMap(t -> !t.getT1() || t.getT2()
                        ? Mono.<Void>empty()
                        : registre.ajouter(EvenementComptable.restitutionAvoir(
                                cle, apprenantId, montantXaf, horloge.instant())).then());
    }

    @Override
    public Mono<Long> solde(String apprenantId) {
        return registre.solde(Comptes.avoir(apprenantId));
    }

    @Override
    public Flux<String> evenementsDesequilibres() {
        return registre.evenementsDesequilibres();
    }
}
