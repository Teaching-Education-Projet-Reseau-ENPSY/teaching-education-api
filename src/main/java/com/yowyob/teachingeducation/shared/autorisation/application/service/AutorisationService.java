package com.yowyob.teachingeducation.shared.autorisation.application.service;

import com.yowyob.teachingeducation.shared.autorisation.application.port.in.GererAutorisationsUseCase;
import com.yowyob.teachingeducation.shared.autorisation.application.port.out.AutorisationRepositoryPort;
import com.yowyob.teachingeducation.shared.autorisation.domain.Appartenance;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.autorisation.domain.RolePlateforme;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
public class AutorisationService implements GererAutorisationsUseCase {

    private final AutorisationRepositoryPort repository;

    public AutorisationService(AutorisationRepositoryPort repository) {
        this.repository = repository;
    }

    @Override
    public Mono<Set<RoleCampus>> rolesDans(String utilisateurId, UUID institutionId) {
        if (utilisateurId == null || institutionId == null) {
            return Mono.just(Set.of());
        }
        return repository.rolesCampus(utilisateurId, institutionId)
                .collect(() -> EnumSet.noneOf(RoleCampus.class), Set::add)
                .map(Set::copyOf);
    }

    @Override
    public Flux<String> utilisateursAyant(UUID institutionId, RoleCampus role) {
        if (institutionId == null || role == null) {
            return Flux.empty();
        }
        return repository.utilisateursAyant(institutionId, role);
    }

    @Override
    public Flux<Appartenance> appartenancesDe(String utilisateurId) {
        return repository.rolesCampusDe(utilisateurId)
                .collectMultimap(AutorisationRepositoryPort.RoleDansInstitution::institutionId,
                        AutorisationRepositoryPort.RoleDansInstitution::role)
                .flatMapMany(parInstitution -> Flux.fromIterable(parInstitution.entrySet()))
                .map(e -> new Appartenance(e.getKey(), utilisateurId, Set.copyOf(e.getValue())));
    }

    @Override
    @Transactional
    public Mono<Void> attribuer(UUID institutionId, String utilisateurId, RoleCampus role) {
        exiger(institutionId, utilisateurId, role);
        return repository.existe(institutionId, utilisateurId, role)
                .flatMap(deja -> deja ? Mono.<Void>empty() : repository.ajouter(institutionId, utilisateurId, role));
    }

    @Override
    @Transactional
    public Mono<Void> retirer(UUID institutionId, String utilisateurId, RoleCampus role) {
        exiger(institutionId, utilisateurId, role);
        return repository.existe(institutionId, utilisateurId, role).flatMap(present -> {
            if (!present) {
                return Mono.<Void>empty();
            }
            Mono<Void> verification = role == RoleCampus.ADMINISTRATEUR
                    ? repository.compter(institutionId, RoleCampus.ADMINISTRATEUR).flatMap(nombre -> nombre <= 1
                            ? Mono.<Void>error(new Erreurs.RegleMetier("DERNIER_ADMINISTRATEUR",
                                    "L'institution doit garder au moins un administrateur."))
                            : Mono.<Void>empty())
                    : Mono.empty();
            return verification.then(Mono.defer(() -> repository.supprimer(institutionId, utilisateurId, role)));
        });
    }

    @Override
    @Transactional
    public Mono<Void> retirerDeInstitution(UUID institutionId, String utilisateurId) {
        // L'administrateur est retiré en dernier : si c'est le dernier, rien n'est retiré du tout.
        return Flux.just(RoleCampus.ADMINISTRATEUR, RoleCampus.FORMATEUR, RoleCampus.ETUDIANT)
                .concatMap(role -> retirer(institutionId, utilisateurId, role))
                .then();
    }

    @Override
    public Mono<Set<RolePlateforme>> rolesPlateformeDe(String utilisateurId) {
        if (utilisateurId == null) {
            return Mono.just(Set.of());
        }
        return repository.rolesPlateforme(utilisateurId).collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public Flux<String> utilisateursPlateforme(RolePlateforme role) {
        return role == null ? Flux.empty() : repository.utilisateursPlateforme(role);
    }

    @Override
    @Transactional
    public Mono<Void> attribuerPlateforme(String utilisateurId, RolePlateforme role) {
        Objects.requireNonNull(utilisateurId, "utilisateurId");
        return repository.existePlateforme(utilisateurId, role)
                .flatMap(deja -> deja ? Mono.<Void>empty() : repository.ajouterPlateforme(utilisateurId, role));
    }

    @Override
    @Transactional
    public Mono<Void> retirerPlateforme(String utilisateurId, RolePlateforme role) {
        return repository.supprimerPlateforme(utilisateurId, role);
    }

    private static void exiger(UUID institutionId, String utilisateurId, RoleCampus role) {
        if (institutionId == null || utilisateurId == null || utilisateurId.isBlank() || role == null) {
            throw new IllegalArgumentException("Institution, utilisateur et rôle sont obligatoires.");
        }
    }
}
