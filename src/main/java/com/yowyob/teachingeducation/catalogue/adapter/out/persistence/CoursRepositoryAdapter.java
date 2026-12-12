package com.yowyob.teachingeducation.catalogue.adapter.out.persistence;

import static org.springframework.data.relational.core.query.Criteria.where;
import static org.springframework.data.relational.core.query.Query.query;

import com.yowyob.teachingeducation.catalogue.application.port.out.CoursRepositoryPort;
import com.yowyob.teachingeducation.catalogue.domain.Contenu;
import com.yowyob.teachingeducation.catalogue.domain.Cours;
import com.yowyob.teachingeducation.catalogue.domain.EtatVersion;
import com.yowyob.teachingeducation.catalogue.domain.ModeDiffusion;
import com.yowyob.teachingeducation.catalogue.domain.ResumeCours;
import com.yowyob.teachingeducation.catalogue.domain.Section;
import com.yowyob.teachingeducation.catalogue.domain.TypeUnite;
import com.yowyob.teachingeducation.catalogue.domain.Unite;
import com.yowyob.teachingeducation.catalogue.domain.VersionCours;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import io.r2dbc.spi.Row;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.Sort;
import org.springframework.data.r2dbc.core.R2dbcEntityTemplate;
import org.springframework.r2dbc.core.DatabaseClient;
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
    public Mono<VersionCours> enregistrerEtat(VersionCours version) {
        // La structure ne change pas : on ne touche que la ligne de la version.
        return template.update(versEntite(version)).thenReturn(version);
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


    // ------------------------------------------------------------------ listes

    private static final String DEPUIS = " FROM catalogue_cours_version v JOIN catalogue_cours c ON c.id = v.cours_id ";
    private static final String CHAMPS = "SELECT c.id AS cours_id, c.auteur_id, c.institution_id, c.diffusion, "
            + "v.numero, v.etat, v.titre, v.description, v.langue, v.cree_le, v.publiee_le";
    private static final String PUBLICS_PUBLIES = " WHERE v.etat = 'PUBLIE' AND c.diffusion <> 'PRIVE_CAMPUS' ";
    private static final String PUBLICS_EN_REVUE = " WHERE v.etat = 'EN_REVUE' AND c.diffusion <> 'PRIVE_CAMPUS' ";
    private static final String CAMPUS_EN_REVUE = " WHERE v.etat = 'EN_REVUE' AND c.institution_id = :institution ";

    @Override
    public Flux<ResumeCours> publicsPublies(PageDemandee page) {
        return resumes(PUBLICS_PUBLIES, " ORDER BY v.publiee_le DESC, v.id ", null, page);
    }

    @Override
    public Mono<Long> compterPublicsPublies() {
        return compter(PUBLICS_PUBLIES, null);
    }

    @Override
    public Flux<ResumeCours> publicsEnRevue(PageDemandee page) {
        return resumes(PUBLICS_EN_REVUE, " ORDER BY v.cree_le, v.id ", null, page);
    }

    @Override
    public Mono<Long> compterPublicsEnRevue() {
        return compter(PUBLICS_EN_REVUE, null);
    }

    @Override
    public Flux<ResumeCours> enRevueDeInstitution(UUID institutionId, PageDemandee page) {
        return resumes(CAMPUS_EN_REVUE, " ORDER BY v.cree_le, v.id ", institutionId, page);
    }

    @Override
    public Mono<Long> compterEnRevueDeInstitution(UUID institutionId) {
        return compter(CAMPUS_EN_REVUE, institutionId);
    }

    /** Les filtres sont des constantes de cette classe ; seules les valeurs sont liées en paramètres. */
    private Flux<ResumeCours> resumes(String filtre, String ordre, UUID institutionId, PageDemandee page) {
        DatabaseClient.GenericExecuteSpec requete = template.getDatabaseClient()
                .sql(CHAMPS + DEPUIS + filtre + ordre + " LIMIT :limite OFFSET :decalage")
                .bind("limite", page.taille())
                .bind("decalage", page.decalage());
        if (institutionId != null) {
            requete = requete.bind("institution", institutionId);
        }
        return requete.map((row, meta) -> versResume(row)).all();
    }

    private Mono<Long> compter(String filtre, UUID institutionId) {
        DatabaseClient.GenericExecuteSpec requete = template.getDatabaseClient()
                .sql("SELECT count(*) AS n" + DEPUIS + filtre);
        if (institutionId != null) {
            requete = requete.bind("institution", institutionId);
        }
        return requete.map((row, meta) -> row.get("n", Long.class)).one();
    }

    private static ResumeCours versResume(Row row) {
        return new ResumeCours(row.get("cours_id", UUID.class), row.get("auteur_id", String.class),
                row.get("institution_id", UUID.class), ModeDiffusion.valueOf(row.get("diffusion", String.class)),
                row.get("numero", Integer.class), EtatVersion.valueOf(row.get("etat", String.class)),
                row.get("titre", String.class), row.get("description", String.class),
                row.get("langue", String.class), row.get("cree_le", Instant.class),
                row.get("publiee_le", Instant.class));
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
