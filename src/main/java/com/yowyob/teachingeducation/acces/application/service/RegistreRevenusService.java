package com.yowyob.teachingeducation.acces.application.service;

import com.yowyob.teachingeducation.acces.application.port.in.RegistreRevenusUseCase;
import com.yowyob.teachingeducation.acces.application.port.out.RegistreRepositoryPort;
import com.yowyob.teachingeducation.acces.domain.Comptes;
import com.yowyob.teachingeducation.acces.domain.EvenementComptable;
import java.time.Clock;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Mono;

/** Registre des revenus : constate les séquestres libérés et sert les relevés. */
@Service
public class RegistreRevenusService implements RegistreRevenusUseCase {

    private final RegistreRepositoryPort registre;
    private final Clock horloge;

    public RegistreRevenusService(RegistreRepositoryPort registre, Clock horloge) {
        this.registre = registre;
        this.horloge = horloge;
    }

    static String cleLiberation(String sequestreId) {
        return "vente-liberee:" + sequestreId;
    }

    @Override
    @Transactional
    public Mono<Void> constaterLiberation(String sequestreId, String vendeurId, long montantXaf,
            long partVendeurXaf, long partPlateformeXaf) {
        if (montantXaf != Math.addExact(partVendeurXaf, partPlateformeXaf)) {
            return Mono.error(new IllegalArgumentException("Séquestre " + sequestreId + " : le prix (" + montantXaf
                    + ") diffère de la part vendeur (" + partVendeurXaf + ") + la part plateforme ("
                    + partPlateformeXaf + ")"));
        }
        EvenementComptable evenement = EvenementComptable.venteLiberee(
                cleLiberation(sequestreId), vendeurId, partVendeurXaf, partPlateformeXaf, horloge.instant());
        return registre.ajouter(evenement).then();
    }

    @Override
    @Transactional
    public Mono<Void> annulerVente(String sequestreId) {
        String cleAnnulation = "vente-liberee-annulee:" + sequestreId;
        return registre.existe(cleAnnulation).flatMap(deja -> deja
                ? Mono.<Void>empty()
                : registre.lire(cleLiberation(sequestreId))
                        .flatMap(origine -> registre.ajouter(origine.inverse(cleAnnulation, horloge.instant())))
                        .then());
    }

    @Override
    public Mono<Long> chiffreAffaires(String vendeurId, Instant du, Instant au) {
        return registre.soldeEntre(Comptes.revenuVendeur(vendeurId), du, au);
    }

    @Override
    public Mono<Long> commissions(Instant du, Instant au) {
        return registre.soldeEntre(Comptes.COMMISSION_PLATEFORME, du, au);
    }
}
