package com.yowyob.teachingeducation.catalogue.application.service;

import com.yowyob.teachingeducation.catalogue.application.port.in.LireUniteUseCase;
import com.yowyob.teachingeducation.catalogue.application.port.out.CoursRepositoryPort;
import com.yowyob.teachingeducation.catalogue.application.port.out.DroitsLecturePort;
import com.yowyob.teachingeducation.catalogue.application.port.out.FichiersPort;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import java.util.UUID;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

/**
 * Lecture d'une unité (voir {@link LireUniteUseCase}). Sans transaction : le lien de lecture est
 * signé par le Kernel, un appel réseau pendant lequel aucune connexion à la base n'est retenue.
 */
@Service
public class LectureUniteService implements LireUniteUseCase {

    private final DroitsLecturePort droits;
    private final CoursRepositoryPort depot;
    private final FichiersPort fichiers;

    public LectureUniteService(DroitsLecturePort droits, CoursRepositoryPort depot, FichiersPort fichiers) {
        this.droits = droits;
        this.depot = depot;
        this.fichiers = fichiers;
    }

    @Override
    public Mono<UniteLue> lire(UUID uniteId) {
        return droits.refus(uniteId)
                .<UniteLue>flatMap(motif -> Mono.error(new Erreurs.AccesRefuse(motif,
                        "Vous n'avez pas le droit de lire cette unité.")))
                .switchIfEmpty(Mono.defer(() -> depot.uniteALire(uniteId)))
                .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Unité introuvable.")))
                .flatMap(unite -> unite.fichierId() == null ? Mono.just(unite)
                        : fichiers.lien(unite.fichierId(), unite.institutionId()).map(unite::avecLien)
                                .defaultIfEmpty(unite));
    }
}
