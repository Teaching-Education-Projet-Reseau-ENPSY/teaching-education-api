package com.yowyob.teachingeducation.catalogue.application;

import com.yowyob.teachingeducation.shared.autorisation.application.port.in.GererAutorisationsUseCase;
import com.yowyob.teachingeducation.shared.autorisation.domain.Appartenance;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.autorisation.domain.RolePlateforme;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Rôles en mémoire : ceux des institutions et ceux de la plateforme. */
final class FausseAutorisation implements GererAutorisationsUseCase {

    private final Map<String, Set<RoleCampus>> roles = new HashMap<>();
    private final Map<String, Set<RolePlateforme>> rolesPlateforme = new HashMap<>();

    void donner(String utilisateur, UUID institution, RoleCampus role) {
        roles.computeIfAbsent(utilisateur + "@" + institution, k -> new HashSet<>()).add(role);
    }

    void donnerPlateforme(String utilisateur) {
        rolesPlateforme.computeIfAbsent(utilisateur, k -> new HashSet<>()).add(RolePlateforme.ADMINISTRATEUR);
    }

    @Override
    public Mono<Set<RoleCampus>> rolesDans(String utilisateurId, UUID institutionId) {
        return Mono.just(Set.copyOf(roles.getOrDefault(utilisateurId + "@" + institutionId, Set.of())));
    }

    @Override
    public Flux<String> utilisateursAyant(UUID institutionId, RoleCampus role) {
        String suffixe = "@" + institutionId;
        return Flux.fromStream(roles.entrySet().stream()
                .filter(e -> e.getKey().endsWith(suffixe) && e.getValue().contains(role))
                .map(e -> e.getKey().substring(0, e.getKey().length() - suffixe.length())));
    }

    @Override
    public Flux<Appartenance> appartenancesDe(String utilisateurId) {
        return Flux.empty();
    }

    @Override
    public Mono<Void> attribuer(UUID institutionId, String utilisateurId, RoleCampus role) {
        donner(utilisateurId, institutionId, role);
        return Mono.empty();
    }

    @Override
    public Mono<Void> retirer(UUID institutionId, String utilisateurId, RoleCampus role) {
        return Mono.empty();
    }

    @Override
    public Mono<Void> retirerDeInstitution(UUID institutionId, String utilisateurId) {
        return Mono.empty();
    }

    @Override
    public Mono<Set<RolePlateforme>> rolesPlateformeDe(String utilisateurId) {
        return Mono.just(Set.copyOf(rolesPlateforme.getOrDefault(utilisateurId, Set.of())));
    }

    @Override
    public Flux<String> utilisateursPlateforme(RolePlateforme role) {
        return Flux.fromStream(rolesPlateforme.entrySet().stream().filter(e -> e.getValue().contains(role))
                .map(Map.Entry::getKey).sorted());
    }

    @Override
    public Mono<Void> attribuerPlateforme(String utilisateurId, RolePlateforme role) {
        return Mono.empty();
    }

    @Override
    public Mono<Void> retirerPlateforme(String utilisateurId, RolePlateforme role) {
        return Mono.empty();
    }
}
