package com.yowyob.teachingeducation.catalogue.adapter.out.persistence;

import static org.springframework.data.relational.core.query.Criteria.where;
import static org.springframework.data.relational.core.query.Query.query;

import com.yowyob.teachingeducation.catalogue.application.port.in.ConsulterEtatCoursUseCase;
import com.yowyob.teachingeducation.catalogue.application.port.in.ConsulterEtatCoursUseCase.EtatCours;
import com.yowyob.teachingeducation.catalogue.application.port.in.ConsulterUnitesUseCase.UniteCatalogue;
import com.yowyob.teachingeducation.catalogue.application.port.in.LireUniteUseCase;
import com.yowyob.teachingeducation.catalogue.application.port.out.CoursRepositoryPort;
import com.yowyob.teachingeducation.catalogue.domain.BadgesCours;
import com.yowyob.teachingeducation.catalogue.domain.CategorieUtilisee;
import com.yowyob.teachingeducation.catalogue.domain.Contenu;
import com.yowyob.teachingeducation.catalogue.domain.Cours;
import com.yowyob.teachingeducation.catalogue.domain.Decision;
import com.yowyob.teachingeducation.catalogue.domain.FiltreEdition;
import com.yowyob.teachingeducation.catalogue.domain.EtatVersion;
import com.yowyob.teachingeducation.catalogue.domain.ModeDiffusion;
import com.yowyob.teachingeducation.catalogue.domain.Niveau;
import com.yowyob.teachingeducation.catalogue.domain.RechercheCatalogue;
import com.yowyob.teachingeducation.catalogue.domain.ResumeCours;
import com.yowyob.teachingeducation.catalogue.domain.Section;
import com.yowyob.teachingeducation.catalogue.domain.TypeUnite;
import com.yowyob.teachingeducation.catalogue.domain.Unite;
import com.yowyob.teachingeducation.catalogue.domain.VersionCours;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import io.r2dbc.spi.Row;
import java.time.Instant;
import java.util.LinkedHashMap;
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
 * (volume faible). Le service l'appelle dans une transaction. Deux éditions simultanées du même
 * brouillon ne se « marchent » pas dessus : la ligne de la version porte une révision ({@code @Version}),
 * mise à jour EN PREMIER ; la seconde édition, fondée sur une révision dépassée, échoue
 * ({@code OptimisticLockingFailureException}, 409 {@code MODIFICATION_CONCURRENTE}).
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
                .flatMap(inseree -> insererStructure(version).thenReturn(avecRevision(version, inseree)));
    }

    @Override
    public Mono<VersionCours> enregistrerVersion(VersionCours version) {
        // La ligne de la version d'abord : contrôle de la révision et verrou de la ligne jusqu'à la fin
        // de la transaction, avant de remplacer la structure.
        return template.update(versEntite(version))
                .flatMap(maj -> template.delete(query(where("version_id").is(version.id())), UniteEntity.class)
                        .then(template.delete(query(where("version_id").is(version.id())), SectionEntity.class))
                        .then(insererStructure(version))
                        .thenReturn(avecRevision(version, maj)));
    }

    @Override
    public Mono<VersionCours> enregistrerEtat(VersionCours version) {
        // La structure ne change pas : on ne touche que la ligne de la version.
        return template.update(versEntite(version)).map(maj -> avecRevision(version, maj));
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
            + "v.numero, v.etat, v.titre, v.description, v.langue, v.cree_le, v.publiee_le, v.categorie, v.niveau, "
            + "v.soumise_le, " + DocumentsBadges.RECONNUE + " AS reconnue, " + DocumentsBadges.CERTIFIANTE
            + " AS certifiante";
    private static final String PUBLICS_PUBLIES = " WHERE v.etat = 'PUBLIE' AND c.diffusion <> 'PRIVE_CAMPUS' ";
    private static final String PUBLICS_EN_REVUE = " WHERE v.etat = 'EN_REVUE' AND c.diffusion <> 'PRIVE_CAMPUS' ";
    private static final String CAMPUS_EN_REVUE = " WHERE v.etat = 'EN_REVUE' AND c.institution_id = :institution ";
    /** Dernière version de chaque cours. */
    private static final String DERNIERE = " AND v.numero = (SELECT max(d.numero) FROM catalogue_cours_version d "
            + "WHERE d.cours_id = c.id) ";
    private static final String PUBLICS_DE_AUTEUR = " WHERE c.institution_id IS NULL AND c.auteur_id = :auteur "
            + DERNIERE;
    private static final String DE_INSTITUTION = " WHERE c.institution_id = :institution " + DERNIERE;
    private static final String ET_AUTEUR = " AND c.auteur_id = :auteur ";
    /**
     * Expression de la recherche plein texte : IDENTIQUE à celle de l'index
     * {@code ix_catalogue_version_recherche} (catalogue-001-schema), sinon l'index n'est pas utilisé.
     */
    private static final String DOCUMENT =
            "to_tsvector('french', v.titre || ' ' || v.description || ' ' || coalesce(v.categorie, ''))";
    private static final String REQUETE = "websearch_to_tsquery('french', :texte)";
    private static final String PLUS_RECENTS = " ORDER BY v.publiee_le DESC, v.id ";
    private static final String PAR_CREATION = " ORDER BY c.cree_le DESC, c.id ";
    /** Files de revue : la plus ancienne soumission d'abord (TE-08-07). */
    private static final String PAR_SOUMISSION = " ORDER BY v.soumise_le, v.id ";

    @Override
    public Flux<ResumeCours> publicsPublies(RechercheCatalogue criteres, PageDemandee page) {
        String ordre = criteres.texte() == null ? PLUS_RECENTS
                : " ORDER BY ts_rank(" + DOCUMENT + ", " + REQUETE + ") DESC, v.publiee_le DESC, v.id ";
        return resumes(filtreRecherche(criteres) + ordre, parametresRecherche(criteres), page);
    }

    @Override
    public Mono<Long> compterPublicsPublies(RechercheCatalogue criteres) {
        return compter(filtreRecherche(criteres), parametresRecherche(criteres));
    }

    @Override
    public Flux<ResumeCours> publicsEnRevue(PageDemandee page) {
        return resumes(PUBLICS_EN_REVUE + PAR_SOUMISSION, Map.of(), page);
    }

    @Override
    public Mono<Long> compterPublicsEnRevue() {
        return compter(PUBLICS_EN_REVUE, Map.of());
    }

    @Override
    public Flux<ResumeCours> enRevueDeInstitution(UUID institutionId, PageDemandee page) {
        return resumes(CAMPUS_EN_REVUE + PAR_SOUMISSION, Map.of("institution", institutionId), page);
    }

    @Override
    public Mono<Long> compterEnRevueDeInstitution(UUID institutionId) {
        return compter(CAMPUS_EN_REVUE, Map.of("institution", institutionId));
    }

    @Override
    public Flux<ResumeCours> publicsDeAuteur(String auteurId, FiltreEdition filtre, PageDemandee page) {
        Map<String, Object> parametres = parametresEdition(filtre);
        parametres.put("auteur", auteurId);
        return resumes(PUBLICS_DE_AUTEUR + filtreEdition(filtre) + PAR_CREATION, parametres, page);
    }

    @Override
    public Mono<Long> compterPublicsDeAuteur(String auteurId, FiltreEdition filtre) {
        Map<String, Object> parametres = parametresEdition(filtre);
        parametres.put("auteur", auteurId);
        return compter(PUBLICS_DE_AUTEUR + filtreEdition(filtre), parametres);
    }

    @Override
    public Flux<ResumeCours> deInstitution(UUID institutionId, String auteurId, FiltreEdition filtre,
            PageDemandee page) {
        Map<String, Object> parametres = parametresInstitution(institutionId, auteurId);
        parametres.putAll(parametresEdition(filtre));
        return resumes(filtreInstitution(auteurId) + filtreEdition(filtre) + PAR_CREATION, parametres, page);
    }

    @Override
    public Mono<Long> compterDeInstitution(UUID institutionId, String auteurId, FiltreEdition filtre) {
        Map<String, Object> parametres = parametresInstitution(institutionId, auteurId);
        parametres.putAll(parametresEdition(filtre));
        return compter(filtreInstitution(auteurId) + filtreEdition(filtre), parametres);
    }

    private static String filtreEdition(FiltreEdition filtre) {
        return (filtre.etat() == null ? "" : " AND v.etat = :etat ")
                + (filtre.diffusion() == null ? "" : " AND c.diffusion = :diffusion ");
    }

    private static Map<String, Object> parametresEdition(FiltreEdition filtre) {
        Map<String, Object> parametres = new LinkedHashMap<>();
        if (filtre.etat() != null) {
            parametres.put("etat", filtre.etat().name());
        }
        if (filtre.diffusion() != null) {
            parametres.put("diffusion", filtre.diffusion().name());
        }
        return parametres;
    }

    @Override
    public Flux<CategorieUtilisee> categoriesPubliques() {
        // Regroupement sans tenir compte de la casse ; le libellé affiché est le plus fréquent.
        return template.getDatabaseClient().sql("SELECT mode() WITHIN GROUP (ORDER BY v.categorie) AS categorie, "
                        + "count(*) AS n" + DEPUIS + PUBLICS_PUBLIES + " AND v.categorie IS NOT NULL "
                        + "GROUP BY lower(v.categorie) ORDER BY n DESC, categorie")
                .map((row, meta) -> new CategorieUtilisee(row.get("categorie", String.class),
                        row.get("n", Long.class)))
                .all();
    }

    // ------------------------------------------------------------------ historique de revue

    @Override
    public Mono<Decision> enregistrerDecision(Decision d) {
        return template.insert(new DecisionEntity(d.id(), d.coursId(), d.numero(), d.type().name(), d.motif(),
                d.acteurId(), d.decideLe())).thenReturn(d);
    }

    @Override
    public Flux<Decision> decisions(UUID coursId, PageDemandee page) {
        return template.select(DecisionEntity.class)
                .matching(query(where("cours_id").is(coursId))
                        .sort(Sort.by(Sort.Order.desc("decide_le"), Sort.Order.desc("id")))
                        .limit(page.taille()).offset(page.decalage()))
                .all()
                .map(e -> new Decision(e.id(), e.coursId(), e.numero(), Decision.Type.valueOf(e.decision()), e.motif(),
                        e.acteurId(), e.decideLe()));
    }

    @Override
    public Mono<Long> compterDecisions(UUID coursId) {
        return template.count(query(where("cours_id").is(coursId)), DecisionEntity.class);
    }

    private static String filtreRecherche(RechercheCatalogue criteres) {
        StringBuilder filtre = new StringBuilder(PUBLICS_PUBLIES);
        if (criteres.texte() != null) {
            filtre.append(" AND ").append(DOCUMENT).append(" @@ ").append(REQUETE).append(' ');
        }
        if (criteres.langue() != null) {
            filtre.append(" AND v.langue = :langue ");
        }
        if (criteres.diffusion() != null) {
            filtre.append(" AND c.diffusion = :diffusion ");
        }
        if (criteres.categorie() != null) {
            filtre.append(" AND lower(v.categorie) = lower(:categorie) ");
        }
        if (criteres.niveau() != null) {
            filtre.append(" AND v.niveau = :niveau ");
        }
        if (criteres.auteurId() != null) {
            filtre.append(" AND c.auteur_id = :auteur ");
        }
        if (criteres.reconnue() != null) {
            filtre.append(criteres.reconnue() ? " AND " : " AND NOT ").append(DocumentsBadges.RECONNUE).append(' ');
        }
        if (criteres.certifiante() != null) {
            filtre.append(criteres.certifiante() ? " AND " : " AND NOT ").append(DocumentsBadges.CERTIFIANTE)
                    .append(' ');
        }
        if (criteres.institutionId() != null) {
            filtre.append(" AND ").append(DocumentsBadges.CERTIFIEE_PAR).append(' ');
        }
        return filtre.toString();
    }

    private static Map<String, Object> parametresRecherche(RechercheCatalogue criteres) {
        Map<String, Object> parametres = new LinkedHashMap<>();
        if (criteres.texte() != null) {
            parametres.put("texte", criteres.texte());
        }
        if (criteres.langue() != null) {
            parametres.put("langue", criteres.langue());
        }
        if (criteres.diffusion() != null) {
            parametres.put("diffusion", criteres.diffusion().name());
        }
        if (criteres.categorie() != null) {
            parametres.put("categorie", criteres.categorie());
        }
        if (criteres.niveau() != null) {
            parametres.put("niveau", criteres.niveau().name());
        }
        if (criteres.auteurId() != null) {
            parametres.put("auteur", criteres.auteurId());
        }
        if (criteres.institutionId() != null) {
            parametres.put("certifiee_par", criteres.institutionId());
        }
        return parametres;
    }

    private static String filtreInstitution(String auteurId) {
        return auteurId == null ? DE_INSTITUTION : DE_INSTITUTION + ET_AUTEUR;
    }

    /** Modifiable : les appelants y ajoutent les paramètres des filtres. */
    private static Map<String, Object> parametresInstitution(UUID institutionId, String auteurId) {
        Map<String, Object> parametres = new LinkedHashMap<>();
        parametres.put("institution", institutionId);
        if (auteurId != null) {
            parametres.put("auteur", auteurId);
        }
        return parametres;
    }

    /**
     * Les filtres et les tris sont des constantes de cette classe ; seules les valeurs (saisies par
     * l'utilisateur comprises) sont liées en paramètres, jamais concaténées.
     */
    private Flux<ResumeCours> resumes(String filtreEtOrdre, Map<String, Object> parametres, PageDemandee page) {
        DatabaseClient.GenericExecuteSpec requete = template.getDatabaseClient()
                .sql(CHAMPS + DEPUIS + filtreEtOrdre + " LIMIT :limite OFFSET :decalage")
                .bind("limite", page.taille())
                .bind("decalage", page.decalage());
        for (Map.Entry<String, Object> p : parametres.entrySet()) {
            requete = requete.bind(p.getKey(), p.getValue());
        }
        return requete.map((row, meta) -> versResume(row)).all();
    }

    private Mono<Long> compter(String filtre, Map<String, Object> parametres) {
        DatabaseClient.GenericExecuteSpec requete = template.getDatabaseClient()
                .sql("SELECT count(*) AS n" + DEPUIS + filtre);
        for (Map.Entry<String, Object> p : parametres.entrySet()) {
            requete = requete.bind(p.getKey(), p.getValue());
        }
        return requete.map((row, meta) -> row.get("n", Long.class)).one();
    }

    private static ResumeCours versResume(Row row) {
        return new ResumeCours(row.get("cours_id", UUID.class), row.get("auteur_id", String.class),
                row.get("institution_id", UUID.class), ModeDiffusion.valueOf(row.get("diffusion", String.class)),
                row.get("numero", Integer.class), EtatVersion.valueOf(row.get("etat", String.class)),
                row.get("titre", String.class), row.get("description", String.class),
                row.get("langue", String.class), row.get("cree_le", Instant.class),
                row.get("publiee_le", Instant.class), row.get("categorie", String.class),
                niveau(row.get("niveau", String.class)), row.get("soumise_le", Instant.class),
                Boolean.TRUE.equals(row.get("reconnue", Boolean.class)),
                Boolean.TRUE.equals(row.get("certifiante", Boolean.class)));
    }

    @Override
    public Mono<BadgesCours> badges(UUID coursId, int numero) {
        return template.getDatabaseClient().sql("SELECT " + DocumentsBadges.RECONNUE + " AS reconnue, "
                        + DocumentsBadges.CERTIFIANTE + " AS certifiante FROM catalogue_cours c "
                        + "JOIN catalogue_cours_version v ON v.cours_id = c.id WHERE c.id = :c AND v.numero = :n")
                .bind("c", coursId).bind("n", numero)
                .map((row, meta) -> new BadgesCours(Boolean.TRUE.equals(row.get("reconnue", Boolean.class)),
                        Boolean.TRUE.equals(row.get("certifiante", Boolean.class))))
                .one().defaultIfEmpty(BadgesCours.aucun());
    }

    @Override
    public Mono<UniteCatalogue> unite(UUID uniteId) {
        // Versions publiées une fois (publiée, remplacée, retirée) : la plus récente qui contient l'unité.
        return template.getDatabaseClient().sql(UNITE_PUBLIEE + "WHERE u.unite_id = :u AND " + PUBLIEE_UNE_FOIS
                        + "ORDER BY v.numero DESC LIMIT 1")
                .bind("u", uniteId)
                .map((row, meta) -> uniteCatalogue(row))
                .one();
    }

    @Override
    public Flux<UniteCatalogue> unitesDuCours(UUID coursId) {
        return template.getDatabaseClient().sql(UNITE_PUBLIEE + "JOIN catalogue_section s ON s.id = u.section_id "
                        + "WHERE c.id = :c AND v.numero = (SELECT max(v2.numero) FROM catalogue_cours_version v2 "
                        + "WHERE v2.cours_id = :c AND v2.etat IN ('PUBLIE', 'REMPLACEE', 'RETIRE')) "
                        + "ORDER BY s.ordre, u.ordre")
                .bind("c", coursId)
                .map((row, meta) -> uniteCatalogue(row))
                .all();
    }

    @Override
    public Mono<EtatCours> etatDuCours(UUID coursId) {
        // La plus récente version publiée une fois est PUBLIE ou RETIRE : une version n'est REMPLACEE que
        // par une plus récente, elle-même publiée.
        return template.getDatabaseClient().sql("SELECT c.id, c.institution_id, v.numero, v.etat" + DEPUIS
                        + "WHERE c.id = :c AND " + PUBLIEE_UNE_FOIS + "ORDER BY v.numero DESC LIMIT 1")
                .bind("c", coursId)
                .map((row, meta) -> new EtatCours(row.get("id", UUID.class), row.get("institution_id", UUID.class),
                        EtatVersion.PUBLIE.name().equals(row.get("etat", String.class))
                                ? ConsulterEtatCoursUseCase.Etat.PUBLIE : ConsulterEtatCoursUseCase.Etat.RETIRE,
                        row.get("numero", Integer.class)))
                .one();
    }

    @Override
    public Mono<LireUniteUseCase.UniteLue> uniteALire(UUID uniteId) {
        return template.getDatabaseClient().sql(UNITE_PUBLIEE + "WHERE u.unite_id = :u AND " + PUBLIEE_UNE_FOIS
                        + "ORDER BY v.numero DESC LIMIT 1")
                .bind("u", uniteId)
                .map((row, meta) -> new LireUniteUseCase.UniteLue(row.get("unite_id", UUID.class),
                        row.get("cours_id", UUID.class), row.get("numero", Integer.class),
                        row.get("institution_id", UUID.class), row.get("titre", String.class),
                        TypeUnite.valueOf(row.get("type", String.class)),
                        Boolean.TRUE.equals(row.get("telechargeable", Boolean.class)),
                        row.get("nombre_elements", Integer.class), row.get("texte", String.class),
                        row.get("url", String.class), row.get("fichier_id", UUID.class), null))
                .one();
    }

    /** Unités des versions publiées une fois (publiée, remplacée, retirée) : un brouillon n'est jamais servi. */
    private static final String UNITE_PUBLIEE = "SELECT u.unite_id, c.id AS cours_id, v.numero, c.institution_id, "
            + "c.auteur_id, u.titre, u.type, u.obligatoire, u.telechargeable, u.apercu, u.nombre_elements, "
            + "u.fichier_id, u.texte, u.url FROM catalogue_unite u "
            + "JOIN catalogue_cours_version v ON v.id = u.version_id "
            + "JOIN catalogue_cours c ON c.id = v.cours_id ";
    private static final String PUBLIEE_UNE_FOIS = "v.etat IN ('PUBLIE', 'REMPLACEE', 'RETIRE') ";

    private static UniteCatalogue uniteCatalogue(io.r2dbc.spi.Readable row) {
        return new UniteCatalogue(row.get("unite_id", UUID.class), row.get("cours_id", UUID.class),
                row.get("numero", Integer.class), row.get("institution_id", UUID.class),
                row.get("auteur_id", String.class), TypeUnite.valueOf(row.get("type", String.class)),
                Boolean.TRUE.equals(row.get("obligatoire", Boolean.class)),
                Boolean.TRUE.equals(row.get("apercu", Boolean.class)), row.get("nombre_elements", Integer.class),
                Boolean.TRUE.equals(row.get("telechargeable", Boolean.class)));
    }

    private static Niveau niveau(String valeur) {
        return valeur == null ? null : Niveau.valueOf(valeur);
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
                v.description(), v.langue(), domaine, v.motifDecision(), v.creeLe(), v.publieeLe(), v.categorie(),
                niveau(v.niveau()), v.soumiseLe(), revision(v.revision()));
    }

    // ------------------------------------------------------------------ conversions

    private static CoursEntity versEntite(Cours c) {
        return new CoursEntity(c.id(), c.auteurId(), c.institutionId(), c.diffusion().name(), c.creeLe(),
                c.revision());
    }

    private static Cours coursDomaine(CoursEntity e) {
        return new Cours(e.id(), e.auteurId(), e.institutionId(), ModeDiffusion.valueOf(e.diffusion()), e.creeLe(),
                revision(e.revision()));
    }

    private static VersionEntity versEntite(VersionCours v) {
        return new VersionEntity(v.id(), v.coursId(), v.numero(), v.etat().name(), v.titre(), v.description(),
                v.langue(), v.motifDecision(), v.creeLe(), v.publieeLe(), v.categorie(),
                v.niveau() == null ? null : v.niveau().name(), v.soumiseLe(), v.revision());
    }

    /** La version du domaine, avec la révision que la base vient de lui attribuer. */
    private static VersionCours avecRevision(VersionCours v, VersionEntity enregistree) {
        return new VersionCours(v.id(), v.coursId(), v.numero(), v.etat(), v.titre(), v.description(), v.langue(),
                v.sections(), v.motifDecision(), v.creeLe(), v.publieeLe(), v.categorie(), v.niveau(), v.soumiseLe(),
                revision(enregistree.revision()));
    }

    private static long revision(Long revision) {
        return revision == null ? 0L : revision;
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
