package com.yowyob.teachingeducation.shared.autorisation.application.port.out;

import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.autorisation.domain.RolePlateforme;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface AutorisationRepositoryPort {

    Flux<RoleCampus> rolesCampus(String utilisateurId, UUID institutionId);

    /** Couples (institution, rôle) de l'utilisateur. */
    Flux<RoleDansInstitution> rolesCampusDe(String utilisateurId);

    Mono<Boolean> existe(UUID institutionId, String utilisateurId, RoleCampus role);

    Mono<Void> ajouter(UUID institutionId, String utilisateurId, RoleCampus role);

    Mono<Void> supprimer(UUID institutionId, String utilisateurId, RoleCampus role);

    Mono<Long> compter(UUID institutionId, RoleCampus role);

    Flux<String> utilisateursAyant(UUID institutionId, RoleCampus role);

    Flux<RolePlateforme> rolesPlateforme(String utilisateurId);

    Flux<String> utilisateursPlateforme(RolePlateforme role);

    Mono<Boolean> existePlateforme(String utilisateurId, RolePlateforme role);

    Mono<Void> ajouterPlateforme(String utilisateurId, RolePlateforme role);

    Mono<Void> supprimerPlateforme(String utilisateurId, RolePlateforme role);

    record RoleDansInstitution(UUID institutionId, RoleCampus role) {
    }
}
