package com.yowyob.teachingeducation.catalogue.adapter.out.persistence;

import static org.springframework.data.relational.core.query.Criteria.where;
import static org.springframework.data.relational.core.query.Query.query;

import com.yowyob.teachingeducation.catalogue.application.port.out.CoursRepositoryPort;
import com.yowyob.teachingeducation.catalogue.domain.Contenu;
import com.yowyob.teachingeducation.catalogue.domain.Cours;
import com.yowyob.teachingeducation.catalogue.domain.EtatVersion;
import com.yowyob.teachingeducation.catalogue.domain.ModeDiffusion;
import com.yowyob.teachingeducation.catalogue.domain.Section;
import com.yowyob.teachingeducation.catalogue.domain.TypeUnite;
import com.yowyob.teachingeducation.catalogue.domain.Unite;
import com.yowyob.teachingeducation.catalogue.domain.VersionCours;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.Sort;
import org.springframework.data.r2dbc.core.R2dbcEntityTemplate;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Implémentation R2DBC. Création par {@code insert} (jamais {@code save}, voir CONVENTIONS §8).
 *
 * <p>La structure d'une version (sections et unités) est REMPLACÉE en bloc à chaque
 * enregistrement : supprimer puis réinsérer. C'est simple et sûr pour l'édition d'un brouillon
 * (volume faible). Le service l'appelle dans une transaction. Limite connue : deux éditions
 * simultanées du même brouillon se « marchent dessus » (la dernière gagne).
 */
@Repository
class CoursRepositoryAdapter implements CoursRepositoryPort {

    private final R2dbcEntityTemplate template;

    CoursRepositoryAdapter(R2dbcEntityTemplate template) {
        this.template = template;
    }

    // ------------------------------------------------------------------ cours

    @Override
    public Mono<Cours> enregistrerCours(Cours cours) {
        return template.insert(versEntite(cours)).map(CoursRepositoryAdapter::coursDomaine);
    }

    @Override
    public Mono<Cours> trouverCours(UUID coursId) {
        return template.selectOne(query(where("id").is(coursId)), CoursEntity.class)
                .map(CoursRepositoryAdapter::coursDomaine);
    }

    @Override
    public Mono<Cours> modifierCours(Cours cours) {
        return template.update(versEntite(cours)).map(CoursRepositoryAdapter::coursDomaine);
    }

    // ------------------------------------------------------------------ versions

    @Override
    public Mono<VersionCours> insererVersion(VersionCours version) {
        return template.insert(versEntite(version))
                .then(insererStructure(version))
                .thenReturn(version);
    }

    @Override
    public Mono<VersionCours> enregistrerVersion(VersionCours version) {
        return template.update(versEntite(version))
                .then(template.delete(query(where("version_id").is(version.id())), UniteEntity.class))
                .then(template.delete(query(where("version_id").is(version.id())), SectionEntity.class))
                .then(insererStructure(version))
                .thenReturn(version);
    }

    @Override
    public Mono<VersionCours> derniereVersion(UUID coursId) {
        return template.select(VersionEntity.class)
                .matching(query(where("cours_id").is(coursId)).sort(Sort.by(Sort.Order.desc("numero"))).limit(1))
                .first()
                .flatMap(this::charger);
    }

    @Override
    public Mono<VersionCours> version(UUID coursId, int numero) {
        return template.selectOne(query(where("cours_id").is(coursId).and("numero").is(numero)), VersionEntity.class)
                .flatMap(this::charger);
    }

    @Override
    public Mono<VersionCours> versionPubliee(UUID coursId) {
        return template.selectOne(query(where("cours_id").is(coursId).and("etat").is(EtatVersion.PUBLIE.name())),
                VersionEntity.class).flatMap(this::charger);
    }

    // ------------------------------------------------------------------ structure

    /** Sections d'abord (clé étrangère), puis leurs unités, dans l'ordre. */
    private Mono<Void> insererStructure(VersionCours version) {
        return Flux.fromIterable(version.sections())
                .concatMap(section -> template.insert(versEntite(version, section))
                        .thenMany(Flux.fromIterable(section.unites())
                                .concatMap(unite -> template.insert(versEntite(version, section, unite)))))
                .then();
    }

    private Mono<VersionCours> charger(VersionEntity version) {
        Mono<List<SectionEntity>> sections = template.select(SectionEntity.class)
                .matching(query(where("version_id").is(version.id())).sort(Sort.by("ordre")))
                .all().collectList();
        Mono<List<UniteEntity>> unites = template.select(UniteEntity.class)
                .matching(query(where("version_id").is(version.id())).sort(Sort.by("ordre")))
                .all().collectList();
        return Mono.zip(sections, unites).map(t -> assembler(version, t.getT1(), t.getT2()));
    }

    private static VersionCours assembler(VersionEntity v, List<SectionEntity> sections, List<UniteEntity> unites) {
        Map<UUID, List<UniteEntity>> parSection = unites.stream()
                .collect(Collectors.groupingBy(UniteEntity::sectionId));
        List<Section> domaine = sections.stream()
                .map(s -> new Section(s.id(), s.titre(), s.ordre(),
                        parSection.getOrDefault(s.id(), List.of()).stream()
                                .map(CoursRepositoryAdapter::uniteDomaine).toList()))
                .toList();
        return new VersionCours(v.id(), v.coursId(), v.numero(), EtatVersion.valueOf(v.etat()), v.titre(),
                v.description(), v.langue(), domaine, v.motifDecision(), v.creeLe(), v.publieeLe());
    }

    // ------------------------------------------------------------------ conversions

    private static CoursEntity versEntite(Cours c) {
        return new CoursEntity(c.id(), c.auteurId(), c.institutionId(), c.diffusion().name(), c.creeLe());
    }

    private static Cours coursDomaine(CoursEntity e) {
        return new Cours(e.id(), e.auteurId(), e.institutionId(), ModeDiffusion.valueOf(e.diffusion()), e.creeLe());
    }

    private static VersionEntity versEntite(VersionCours v) {
        return new VersionEntity(v.id(), v.coursId(), v.numero(), v.etat().name(), v.titre(), v.description(),
                v.langue(), v.motifDecision(), v.creeLe(), v.publieeLe());
    }

    private static SectionEntity versEntite(VersionCours v, Section s) {
        return new SectionEntity(s.id(), v.id(), s.titre(), s.ordre());
    }

    private static UniteEntity versEntite(VersionCours v, Section s, Unite u) {
        Contenu c = u.contenu();
        return new UniteEntity(UUID.randomUUID(), u.id(), v.id(), s.id(), u.titre(), u.ordre(), u.type().name(),
                u.obligatoire(), u.telechargeable(), u.apercu(), u.nombreElements(),
                c == null ? null : c.fichierId(), c == null ? null : c.texte(), c == null ? null : c.url());
    }

    private static Unite uniteDomaine(UniteEntity e) {
        Contenu contenu = e.fichierId() != null ? Contenu.deFichier(e.fichierId())
                : e.texte() != null ? Contenu.deTexte(e.texte())
                : e.url() != null ? Contenu.deLien(e.url()) : null;
        return new Unite(e.uniteId(), e.titre(), e.ordre(), TypeUnite.valueOf(e.type()), e.obligatoire(),
                e.telechargeable(), e.apercu(), e.nombreElements(), contenu);
    }
}
