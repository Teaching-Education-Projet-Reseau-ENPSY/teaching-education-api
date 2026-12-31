package com.yowyob.teachingeducation.catalogue.application;

import com.yowyob.teachingeducation.catalogue.application.port.in.ConsulterEtatCoursUseCase;
import com.yowyob.teachingeducation.catalogue.application.port.in.ConsulterEtatCoursUseCase.EtatCours;
import com.yowyob.teachingeducation.catalogue.application.port.in.ConsulterUnitesUseCase.UniteCatalogue;
import com.yowyob.teachingeducation.catalogue.application.port.out.CoursRepositoryPort;
import com.yowyob.teachingeducation.catalogue.domain.BadgesCours;
import com.yowyob.teachingeducation.catalogue.domain.CategorieUtilisee;
import com.yowyob.teachingeducation.catalogue.domain.Cours;
import com.yowyob.teachingeducation.catalogue.domain.Decision;
import com.yowyob.teachingeducation.catalogue.domain.EtatVersion;
import com.yowyob.teachingeducation.catalogue.domain.FiltreEdition;
import com.yowyob.teachingeducation.catalogue.domain.RechercheCatalogue;
import com.yowyob.teachingeducation.catalogue.domain.ResumeCours;
import com.yowyob.teachingeducation.catalogue.domain.VersionCours;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.dao.OptimisticLockingFailureException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Dépôt en mémoire : mêmes contrats que l'adaptateur R2DBC, sans base, verrou optimiste compris
 * (une révision dépassée lève {@link OptimisticLockingFailureException}).
 */
final class FauxDepot implements CoursRepositoryPort {

    private final Map<UUID, Cours> cours = new HashMap<>();
    private final Map<UUID, List<VersionCours>> versions = new HashMap<>();
    private final List<Decision> decisions = new ArrayList<>();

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
        if (cours.get(c.id()).revision() != c.revision()) {
            return Mono.error(new OptimisticLockingFailureException("révision dépassée"));
        }
        Cours maj = new Cours(c.id(), c.auteurId(), c.institutionId(), c.diffusion(), c.creeLe(), c.revision() + 1);
        cours.put(c.id(), maj);
        return Mono.just(maj);
    }

    @Override
    public Mono<VersionCours> insererVersion(VersionCours v) {
        versions.computeIfAbsent(v.coursId(), k -> new ArrayList<>()).add(v);
        return Mono.just(v);
    }

    @Override
    public Mono<VersionCours> enregistrerVersion(VersionCours v) {
        VersionCours existante = versions.get(v.coursId()).stream().filter(e -> e.id().equals(v.id())).findFirst()
                .orElseThrow();
        if (existante.revision() != v.revision()) {
            return Mono.error(new OptimisticLockingFailureException("révision dépassée"));
        }
        VersionCours maj = avecRevision(v, v.revision() + 1);
        remplacer(maj);
        return Mono.just(maj);
    }

    private void remplacer(VersionCours v) {
        versions.get(v.coursId()).replaceAll(existante -> existante.id().equals(v.id()) ? v : existante);
    }

    private static VersionCours avecRevision(VersionCours v, long revision) {
        return new VersionCours(v.id(), v.coursId(), v.numero(), v.etat(), v.titre(), v.description(), v.langue(),
                v.sections(), v.motifDecision(), v.creeLe(), v.publieeLe(), v.categorie(), v.niveau(), v.soumiseLe(),
                revision);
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

    /** Approximation de la recherche plein texte : chaque mot doit figurer dans le titre, la description ou la catégorie. */
    private static Predicate<ResumeCours> repond(RechercheCatalogue r) {
        return resume -> {
            String document = (resume.titre() + " " + resume.description() + " " + resume.categorie())
                    .toLowerCase(Locale.ROOT);
            boolean texte = r.texte() == null || Stream.of(r.texte().toLowerCase(Locale.ROOT).split("\\s+"))
                    .allMatch(document::contains);
            return texte && (r.langue() == null || r.langue().equals(resume.langue()))
                    && (r.diffusion() == null || r.diffusion() == resume.diffusion())
                    && (r.categorie() == null || r.categorie().equalsIgnoreCase(resume.categorie()))
                    && (r.niveau() == null || r.niveau() == resume.niveau())
                    && (r.auteurId() == null || r.auteurId().equals(resume.auteurId()));
        };
    }

    private static Predicate<ResumeCours> filtre(FiltreEdition f) {
        return r -> (f.etat() == null || f.etat() == r.etat()) && (f.diffusion() == null || f.diffusion() == r.diffusion());
    }

    @Override
    public Flux<ResumeCours> publicsPublies(RechercheCatalogue criteres, PageDemandee page) {
        return page(resumes(c -> !c.estDuCampus(), EtatVersion.PUBLIE).stream().filter(repond(criteres)).toList(),
                Comparator.comparing(ResumeCours::publieeLe).reversed(), page);
    }

    @Override
    public Mono<Long> compterPublicsPublies(RechercheCatalogue criteres) {
        return Mono.just(resumes(c -> !c.estDuCampus(), EtatVersion.PUBLIE).stream().filter(repond(criteres)).count());
    }

    @Override
    public Flux<ResumeCours> publicsDeAuteur(String auteurId, FiltreEdition f, PageDemandee page) {
        return page(dernieres(c -> !c.estDuCampus() && c.estDe(auteurId)).stream().filter(filtre(f)).toList(),
                Comparator.comparing(ResumeCours::creeLe).reversed(), page);
    }

    @Override
    public Mono<Long> compterPublicsDeAuteur(String auteurId, FiltreEdition f) {
        return Mono.just(dernieres(c -> !c.estDuCampus() && c.estDe(auteurId)).stream().filter(filtre(f)).count());
    }

    @Override
    public Flux<ResumeCours> deInstitution(UUID institutionId, String auteurId, FiltreEdition f, PageDemandee page) {
        return page(dernieres(campusDe(institutionId, auteurId)).stream().filter(filtre(f)).toList(),
                Comparator.comparing(ResumeCours::creeLe).reversed(), page);
    }

    @Override
    public Mono<Long> compterDeInstitution(UUID institutionId, String auteurId, FiltreEdition f) {
        return Mono.just(dernieres(campusDe(institutionId, auteurId)).stream().filter(filtre(f)).count());
    }

    @Override
    public Flux<CategorieUtilisee> categoriesPubliques() {
        Map<String, List<ResumeCours>> parCle = resumes(c -> !c.estDuCampus(), EtatVersion.PUBLIE).stream()
                .filter(r -> r.categorie() != null)
                .collect(Collectors.groupingBy(r -> r.categorie().toLowerCase(Locale.ROOT)));
        return Flux.fromStream(parCle.values().stream()
                .map(l -> new CategorieUtilisee(l.get(0).categorie(), l.size()))
                .sorted(Comparator.comparingLong(CategorieUtilisee::formations).reversed()
                        .thenComparing(CategorieUtilisee::categorie)));
    }

    @Override
    public Mono<Decision> enregistrerDecision(Decision decision) {
        decisions.add(decision);
        return Mono.just(decision);
    }

    @Override
    public Flux<Decision> decisions(UUID coursId, PageDemandee page) {
        List<Decision> du = new ArrayList<>(decisions.stream().filter(d -> d.coursId().equals(coursId)).toList());
        java.util.Collections.reverse(du);
        return Flux.fromStream(du.stream().skip(page.decalage()).limit(page.taille()));
    }

    @Override
    public Mono<Long> compterDecisions(UUID coursId) {
        return Mono.just(decisions.stream().filter(d -> d.coursId().equals(coursId)).count());
    }

    private static Predicate<Cours> campusDe(UUID institutionId, String auteurId) {
        return c -> institutionId.equals(c.institutionId()) && (auteurId == null || c.estDe(auteurId));
    }

    /** Dernière version de chaque cours retenu. */
    private List<ResumeCours> dernieres(Predicate<Cours> filtre) {
        return versions.entrySet().stream().filter(e -> filtre.test(cours.get(e.getKey()))).map(e -> {
            Cours c = cours.get(e.getKey());
            VersionCours v = e.getValue().stream().max(Comparator.comparingInt(VersionCours::numero)).orElseThrow();
            return resume(c, v, c.creeLe());
        }).toList();
    }

    @Override
    public Flux<ResumeCours> publicsEnRevue(PageDemandee page) {
        return page(resumes(c -> !c.estDuCampus(), EtatVersion.EN_REVUE), Comparator.comparing(ResumeCours::soumiseLe),
                page);
    }

    @Override
    public Mono<Long> compterPublicsEnRevue() {
        return Mono.just((long) resumes(c -> !c.estDuCampus(), EtatVersion.EN_REVUE).size());
    }

    @Override
    public Flux<ResumeCours> enRevueDeInstitution(UUID institutionId, PageDemandee page) {
        return page(resumes(c -> institutionId.equals(c.institutionId()), EtatVersion.EN_REVUE),
                Comparator.comparing(ResumeCours::soumiseLe), page);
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
                    .map(v -> resume(c, v, v.creeLe()));
        }).toList();
    }

    private static ResumeCours resume(Cours c, VersionCours v, Instant creeLe) {
        return new ResumeCours(c.id(), c.auteurId(), c.institutionId(), c.diffusion(), v.numero(), v.etat(), v.titre(),
                v.description(), v.langue(), creeLe, v.publieeLe(), v.categorie(), v.niveau(), v.soumiseLe());
    }

    private static Flux<ResumeCours> page(List<ResumeCours> tous, Comparator<ResumeCours> ordre, PageDemandee page) {
        return Flux.fromStream(tous.stream().sorted(ordre).skip(page.decalage()).limit(page.taille()));
    }

    private final Map<UUID, BadgesCours> badges = new HashMap<>();

    @Override
    public Mono<BadgesCours> badges(UUID coursId, int numero) {
        return Mono.just(badges.getOrDefault(coursId, BadgesCours.aucun()));
    }

    @Override
    public Mono<UniteCatalogue> unite(UUID uniteId) {
        return versions.values().stream().flatMap(List::stream)
                .filter(v -> v.etat() == EtatVersion.PUBLIE || v.etat() == EtatVersion.REMPLACEE
                        || v.etat() == EtatVersion.RETIRE)
                .sorted(Comparator.comparingInt(VersionCours::numero).reversed())
                .flatMap(v -> v.sections().stream().flatMap(s -> s.unites().stream())
                        .filter(u -> u.id().equals(uniteId))
                        .map(u -> {
                            Cours c = cours.get(v.coursId());
                            return new UniteCatalogue(u.id(), c.id(), v.numero(), c.institutionId(), c.auteurId(),
                                    u.type(), u.obligatoire(), u.apercu(), u.nombreElements(), u.telechargeable());
                        }))
                .findFirst().map(Mono::just).orElse(Mono.empty());
    }

    @Override
    public Flux<UniteCatalogue> unitesDuCours(UUID coursId) {
        return Flux.fromStream(versions.getOrDefault(coursId, List.of()).stream()
                .filter(v -> v.etat() == EtatVersion.PUBLIE || v.etat() == EtatVersion.REMPLACEE
                        || v.etat() == EtatVersion.RETIRE)
                .max(Comparator.comparingInt(VersionCours::numero)).stream()
                .flatMap(v -> v.sections().stream().flatMap(s -> s.unites().stream()).map(u -> {
                    Cours c = cours.get(coursId);
                    return new UniteCatalogue(u.id(), c.id(), v.numero(), c.institutionId(), c.auteurId(),
                            u.type(), u.obligatoire(), u.apercu(), u.nombreElements(), u.telechargeable());
                })));
    }

    @Override
    public Mono<EtatCours> etatDuCours(UUID coursId) {
        return Mono.justOrEmpty(versions.getOrDefault(coursId, List.of()).stream()
                .filter(v -> v.etat() == EtatVersion.PUBLIE || v.etat() == EtatVersion.REMPLACEE
                        || v.etat() == EtatVersion.RETIRE)
                .max(Comparator.comparingInt(VersionCours::numero))
                .map(v -> new EtatCours(coursId, cours.get(coursId).institutionId(),
                        v.etat() == EtatVersion.PUBLIE ? ConsulterEtatCoursUseCase.Etat.PUBLIE
                                : ConsulterEtatCoursUseCase.Etat.RETIRE, v.numero())));
    }

    @Override
    public Mono<com.yowyob.teachingeducation.catalogue.application.port.in.LireUniteUseCase.UniteLue> uniteALire(
            UUID uniteId) {
        return unite(uniteId).map(uc -> {
            VersionCours v = versions.get(uc.coursId()).stream().filter(x -> x.numero() == uc.numero()).findFirst()
                    .orElseThrow();
            var u = v.unite(uniteId).orElseThrow();
            var contenu = u.contenu();
            return new com.yowyob.teachingeducation.catalogue.application.port.in.LireUniteUseCase.UniteLue(u.id(),
                    uc.coursId(), uc.numero(), uc.institutionId(), u.titre(), u.type(), u.telechargeable(),
                    u.nombreElements(), contenu == null ? null : contenu.texte(), contenu == null ? null : contenu.url(),
                    contenu == null ? null : contenu.fichierId(), null);
        });
    }

    // ------------------------------------------------------------------ aides de test

    void badges(UUID coursId, BadgesCours valeur) {
        badges.put(coursId, valeur);
    }

    /** Remplace la version, sans contrôle de révision (préparer un état de test). */
    void forcer(VersionCours v) {
        remplacer(v);
    }

    /** Passe la dernière version à l'état donné, sans contrôle. */
    void forcerEtat(UUID coursId, EtatVersion etat) {
        VersionCours v = derniereVersion(coursId).block();
        remplacer(new VersionCours(v.id(), v.coursId(), v.numero(), etat, v.titre(), v.description(),
                v.langue(), v.sections(), v.motifDecision(), v.creeLe(),
                etat == EtatVersion.PUBLIE ? Instant.now() : v.publieeLe(), v.categorie(), v.niveau(),
                etat == EtatVersion.EN_REVUE && v.soumiseLe() == null ? Instant.now() : v.soumiseLe(), v.revision()));
    }

    List<VersionCours> versionsDe(UUID coursId) {
        return List.copyOf(versions.getOrDefault(coursId, List.of()));
    }
}
