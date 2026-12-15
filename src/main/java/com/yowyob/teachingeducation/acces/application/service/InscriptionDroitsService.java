package com.yowyob.teachingeducation.acces.application.service;

import com.yowyob.teachingeducation.acces.application.port.in.AccorderDroitUseCase;
import com.yowyob.teachingeducation.acces.application.port.in.AccorderDroitUseCase.AccorderDroitCommande;
import com.yowyob.teachingeducation.acces.application.port.in.RevoquerDroitUseCase;
import com.yowyob.teachingeducation.acces.application.port.in.SuivreInscriptionUseCase;
import com.yowyob.teachingeducation.acces.application.port.in.SuspendreDroitUseCase;
import com.yowyob.teachingeducation.acces.application.port.out.CoursDuProgrammePort;
import com.yowyob.teachingeducation.acces.application.port.out.EtatInscriptionPort;
import com.yowyob.teachingeducation.acces.domain.OrigineDroit;
import com.yowyob.teachingeducation.acces.domain.TypeCible;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
public class InscriptionDroitsService implements SuivreInscriptionUseCase {

    private final EtatInscriptionPort etats;
    private final CoursDuProgrammePort programmes;
    private final AccorderDroitUseCase accorder;
    private final SuspendreDroitUseCase suspendre;
    private final RevoquerDroitUseCase revoquer;

    public InscriptionDroitsService(EtatInscriptionPort etats, CoursDuProgrammePort programmes,
            AccorderDroitUseCase accorder, SuspendreDroitUseCase suspendre, RevoquerDroitUseCase revoquer) {
        this.etats = etats;
        this.programmes = programmes;
        this.accorder = accorder;
        this.suspendre = suspendre;
        this.revoquer = revoquer;
    }

    @Override
    @Transactional
    public Mono<Void> creee(UUID inscriptionId, UUID institutionId, String etudiantId, UUID programmeVersionId) {
        return etats.lire(inscriptionId)
                .defaultIfEmpty(new EtatInscriptionPort.Etat(false, false))
                .flatMap(etat -> etat.retiree()
                        ? Mono.<Void>empty()
                        : programmes.coursDe(institutionId, programmeVersionId)
                                .flatMapMany(Flux::fromIterable)
                                .concatMap(coursId -> accorder.accorder(new AccorderDroitCommande(
                                        etudiantId, TypeCible.COURS, coursId, institutionId,
                                        OrigineDroit.INSCRIPTION, inscriptionId.toString(), null, null)))
                                .then(Mono.defer(() -> etat.suspendue()
                                        ? suspendre.suspendreParReference(
                                                OrigineDroit.INSCRIPTION, inscriptionId.toString()).then()
                                        : Mono.empty())));
    }

    @Override
    @Transactional
    public Mono<Void> retiree(UUID inscriptionId, UUID institutionId) {
        return etats.noterRetrait(inscriptionId, institutionId)
                .then(revoquer.revoquerParReference(
                        OrigineDroit.INSCRIPTION, inscriptionId.toString(), "désinscription"))
                .then();
    }

    @Override
    @Transactional
    public Mono<Void> suspendue(UUID inscriptionId, UUID institutionId, Instant depuis) {
        return etats.noterSuspension(inscriptionId, institutionId, true, depuis).then(appliquer(inscriptionId));
    }

    @Override
    @Transactional
    public Mono<Void> reactivee(UUID inscriptionId, UUID institutionId, Instant depuis) {
        return etats.noterSuspension(inscriptionId, institutionId, false, depuis).then(appliquer(inscriptionId));
    }

    /** Aligne les droits sur le dernier état noté, quel que soit l'événement qui vient d'arriver. */
    private Mono<Void> appliquer(UUID inscriptionId) {
        return etats.lire(inscriptionId)
                .flatMap(etat -> etat.suspendue()
                        ? suspendre.suspendreParReference(OrigineDroit.INSCRIPTION, inscriptionId.toString())
                        : suspendre.reactiverParReference(OrigineDroit.INSCRIPTION, inscriptionId.toString()))
                .then();
    }
}
