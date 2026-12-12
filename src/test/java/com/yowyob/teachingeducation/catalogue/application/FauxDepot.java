package com.yowyob.teachingeducation.catalogue.application;

import com.yowyob.teachingeducation.catalogue.application.port.out.CoursRepositoryPort;
import com.yowyob.teachingeducation.catalogue.domain.Cours;
import com.yowyob.teachingeducation.catalogue.domain.EtatVersion;
import com.yowyob.teachingeducation.catalogue.domain.ResumeCours;
import com.yowyob.teachingeducation.catalogue.domain.VersionCours;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Stream;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Dépôt en mémoire : mêmes contrats que l'adaptateur R2DBC, sans base. */
final class FauxDepot implements CoursRepositoryPort {

    private final Map<UUID, Cours> cours = new HashMap<>();
    private final Map<UUID, List<VersionCours>> versions = new HashMap<>();

    @Override
    public Mono<Cours> enregistrerCours(Cours c) {
        cours.put(c.id(), c);
        return Mono.just(c);
    }

    @Override
    public Mono<Cours> trouverCours(UUID coursId) {
        return Mono.justOrEmpty(cours.get(coursId));
    }

    @Override
    public Mono<Cours> modifierCours(Cours c) {
        cours.put(c.id(), c);
        return Mono.just(c);
    }

    @Override
    public Mono<VersionCours> insererVersion(VersionCours v) {
        versions.computeIfAbsent(v.coursId(), k -> new ArrayList<>()).add(v);
        return Mono.just(v);
    }

    @Override
    public Mono<VersionCours> enregistrerVersion(VersionCours v) {
        versions.get(v.coursId()).replaceAll(existante -> existante.id().equals(v.id()) ? v : existante);
        return Mono.just(v);
    }

    @Override
    public Mono<VersionCours> enregistrerEtat(VersionCours v) {
        return enregistrerVersion(v);
    }

    @Override
    public Mono<VersionCours> derniereVersion(UUID coursId) {
        return versions.getOrDefault(coursId, List.of()).stream()
                .max(Comparator.comparingInt(VersionCours::numero)).map(Mono::just).orElse(Mono.empty());
    }

    @Override
    public Mono<VersionCours> version(UUID coursId, int numero) {
        return versions.getOrDefault(coursId, List.of()).stream().filter(v -> v.numero() == numero).findFirst()
                .map(Mono::just).orElse(Mono.empty());
    }

    @Override
    public Mono<VersionCours> versionPubliee(UUID coursId) {
        return versions.getOrDefault(coursId, List.of()).stream().filter(v -> v.etat() == EtatVersion.PUBLIE)
                .findFirst().map(Mono::just).orElse(Mono.empty());
    }

    // ------------------------------------------------------------------ listes

    @Override
    public Flux<ResumeCours> publicsPublies(PageDemandee page) {
        return page(resumes(c -> !c.estDuCampus(), EtatVersion.PUBLIE),
                Comparator.comparing(ResumeCours::publieeLe).reversed(), page);
    }

    @Override
    public Mono<Long> compterPublicsPublies() {
        return Mono.just((long) resumes(c -> !c.estDuCampus(), EtatVersion.PUBLIE).size());
    }

    @Override
    public Flux<ResumeCours> publicsEnRevue(PageDemandee page) {
        return page(resumes(c -> !c.estDuCampus(), EtatVersion.EN_REVUE), Comparator.comparing(ResumeCours::creeLe),
                page);
    }

    @Override
    public Mono<Long> compterPublicsEnRevue() {
        return Mono.just((long) resumes(c -> !c.estDuCampus(), EtatVersion.EN_REVUE).size());
    }

    @Override
    public Flux<ResumeCours> enRevueDeInstitution(UUID institutionId, PageDemandee page) {
        return page(resumes(c -> institutionId.equals(c.institutionId()), EtatVersion.EN_REVUE),
                Comparator.comparing(ResumeCours::creeLe), page);
    }

    @Override
    public Mono<Long> compterEnRevueDeInstitution(UUID institutionId) {
        return Mono.just((long) resumes(c -> institutionId.equals(c.institutionId()), EtatVersion.EN_REVUE).size());
    }

    private List<ResumeCours> resumes(Predicate<Cours> filtre, EtatVersion etat) {
        return versions.entrySet().stream().flatMap(e -> {
            Cours c = cours.get(e.getKey());
            if (!filtre.test(c)) {
                return Stream.<ResumeCours>empty();
            }
            return e.getValue().stream().filter(v -> v.etat() == etat)
                    .map(v -> new ResumeCours(c.id(), c.auteurId(), c.institutionId(), c.diffusion(), v.numero(),
                            v.etat(), v.titre(), v.description(), v.langue(), v.creeLe(), v.publieeLe()));
        }).toList();
    }

    private static Flux<ResumeCours> page(List<ResumeCours> tous, Comparator<ResumeCours> ordre, PageDemandee page) {
        return Flux.fromStream(tous.stream().sorted(ordre).skip(page.decalage()).limit(page.taille()));
    }

    // ------------------------------------------------------------------ aides de test

    /** Remplace la dernière version (préparer un état de test). */
    void forcer(VersionCours v) {
        enregistrerVersion(v).block();
    }

    /** Passe la dernière version à l'état donné, sans contrôle. */
    void forcerEtat(UUID coursId, EtatVersion etat) {
        VersionCours v = derniereVersion(coursId).block();
        enregistrerVersion(new VersionCours(v.id(), v.coursId(), v.numero(), etat, v.titre(), v.description(),
                v.langue(), v.sections(), v.motifDecision(), v.creeLe(),
                etat == EtatVersion.PUBLIE ? Instant.now() : v.publieeLe())).block();
    }

    List<VersionCours> versionsDe(UUID coursId) {
        return List.copyOf(versions.getOrDefault(coursId, List.of()));
    }
}
