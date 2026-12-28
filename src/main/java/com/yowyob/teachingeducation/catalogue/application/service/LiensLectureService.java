package com.yowyob.teachingeducation.catalogue.application.service;

import com.yowyob.teachingeducation.catalogue.application.port.in.GererCoursUseCase.CoursDetail;
import com.yowyob.teachingeducation.catalogue.application.port.in.LireContenusUseCase;
import com.yowyob.teachingeducation.catalogue.application.port.out.FichiersPort;
import com.yowyob.teachingeducation.catalogue.domain.Unite;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.util.function.Tuples;

/** Liens de lecture des fichiers d'un cours déjà contrôlé (voir {@link LireContenusUseCase}). */
@Service
public class LiensLectureService implements LireContenusUseCase {

    private final FichiersPort fichiers;

    public LiensLectureService(FichiersPort fichiers) {
        this.fichiers = fichiers;
    }

    @Override
    public Mono<Map<UUID, String>> liensDeLecture(CoursDetail detail) {
        UUID institutionId = detail.cours().institutionId();
        return Flux.fromStream(detail.version().sections().stream().flatMap(s -> s.unites().stream()))
                .filter(u -> u.contenu() != null && u.contenu().fichierId() != null)
                .concatMap(u -> lien(u, institutionId))
                .collectMap(t -> t.getT1(), t -> t.getT2());
    }

    private Mono<reactor.util.function.Tuple2<UUID, String>> lien(Unite u, UUID institutionId) {
        return fichiers.lien(u.contenu().fichierId(), institutionId).map(url -> Tuples.of(u.id(), url));
    }
}
