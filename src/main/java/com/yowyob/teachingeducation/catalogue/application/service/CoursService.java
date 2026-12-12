package com.yowyob.teachingeducation.catalogue.application.service;

import static com.yowyob.teachingeducation.catalogue.application.service.Traductions.traduire;

import com.yowyob.teachingeducation.catalogue.application.evenement.RevueDemandee;
import com.yowyob.teachingeducation.catalogue.application.port.in.GererCoursUseCase;
import com.yowyob.teachingeducation.catalogue.application.port.out.CoursRepositoryPort;
import com.yowyob.teachingeducation.catalogue.application.port.out.FichiersPort;
import com.yowyob.teachingeducation.catalogue.domain.Contenu;
import com.yowyob.teachingeducation.catalogue.domain.Cours;
import com.yowyob.teachingeducation.catalogue.domain.Decision;
import com.yowyob.teachingeducation.catalogue.domain.FiltreEdition;
import com.yowyob.teachingeducation.catalogue.domain.ModeDiffusion;
import com.yowyob.teachingeducation.catalogue.domain.ResumeCours;
import com.yowyob.teachingeducation.catalogue.domain.Unite;
import com.yowyob.teachingeducation.catalogue.domain.ViolationRegle;
import com.yowyob.teachingeducation.catalogue.domain.VersionCours;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.evenement.EvenementAPublier;
import com.yowyob.teachingeducation.shared.evenement.PublicationEvenements;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import com.yowyob.teachingeducation.shared.web.ErreurApplication;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import java.time.Instant;
import java.util.UUID;
import java.util.function.BiFunction;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Mono;

/**
 * Édition d'un cours. Chaque cas d'utilisation : (1) établit QUI agit et s'il en a le droit
 * ({@link #habilite}), (2) charge la dernière version, (3) applique une règle du domaine, (4)
 * enregistre. Les règles métier sont dans {@code domain} ; ici, seulement les droits et
 * l'orchestration.
 *
 * <p>{@code @Transactional} : l'enregistrement d'une version remplace plusieurs lignes (sections,
 * unités) ; tout réussit ou rien n'est écrit.
 */
@Service
@Transactional
public class CoursService implements GererCoursUseCase {

    private static final String COURS_INTROUVABLE = "Cours introuvable.";

    static final String REVUE_DEMANDEE = "catalogue.revue.demandee";

    private final ContexteRequete contexte;
    private final CoursRepositoryPort depot;
    private final FichiersPort fichiers;
    private final PublicationEvenements evenements;

    public CoursService(ContexteRequete contexte, CoursRepositoryPort depot, FichiersPort fichiers,
            PublicationEvenements evenements) {
        this.contexte = contexte;
        this.depot = depot;
        this.fichiers = fichiers;
        this.evenements = evenements;
    }

    // ------------------------------------------------------------------ création et lecture

    @Override
    public Mono<CoursDetail> creer(CreerCoursCommande commande) {
        Mono<Auteur> auteur = commande.diffusion() == ModeDiffusion.PRIVE_CAMPUS
                ? contexte.institution(RoleCampus.FORMATEUR, RoleCampus.ADMINISTRATEUR)
                        .map(ctx -> new Auteur(ctx.utilisateurId(), ctx.institutionId()))
                : contexte.utilisateur().map(moi -> new Auteur(moi.id(), null));
        return traduire(auteur.flatMap(a -> {
            Cours cours = Cours.nouveau(a.utilisateurId(), a.institutionId(), commande.diffusion());
            VersionCours version = VersionCours.premiere(cours.id(), commande.titre(), commande.description(),
                    commande.langue(), commande.categorie(), commande.niveau());
            return depot.enregistrerCours(cours)
                    .then(depot.insererVersion(version))
                    .map(enregistree -> new CoursDetail(cours, enregistree));
        }));
    }

    @Override
    @Transactional(readOnly = true)
    public Mono<PageReponse<ResumeCours>> mesCours(FiltreEdition filtre, PageDemandee page) {
        FiltreEdition f = filtre == null ? FiltreEdition.aucun() : filtre;
        return contexte.utilisateur().flatMap(moi -> PageReponse.de(depot.publicsDeAuteur(moi.id(), f, page),
                depot.compterPublicsDeAuteur(moi.id(), f), page));
    }

    @Override
    @Transactional(readOnly = true)
    public Mono<PageReponse<ResumeCours>> coursDuCampus(FiltreEdition filtre, PageDemandee page) {
        FiltreEdition f = filtre == null ? FiltreEdition.aucun() : filtre;
        return contexte.institution(RoleCampus.FORMATEUR, RoleCampus.ADMINISTRATEUR).flatMap(ctx -> {
            String auteur = ctx.a(RoleCampus.ADMINISTRATEUR) ? null : ctx.utilisateurId();
            return PageReponse.de(depot.deInstitution(ctx.institutionId(), auteur, f, page),
                    depot.compterDeInstitution(ctx.institutionId(), auteur, f), page);
        });
    }

    @Override
    @Transactional(readOnly = true)
    public Mono<PageReponse<Decision>> decisions(UUID coursId, PageDemandee page) {
        return traduire(habilite(coursId).flatMap(h -> PageReponse.de(depot.decisions(coursId, page),
                depot.compterDecisions(coursId), page)));
    }

    @Override
    @Transactional(readOnly = true)
    public Mono<CoursDetail> consulter(UUID coursId, Integer numeroVersion) {
        return traduire(habilite(coursId).map(Habilite::cours).flatMap(cours -> (numeroVersion == null
                ? depot.derniereVersion(coursId)
                : depot.version(coursId, numeroVersion))
                .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Version introuvable.")))
                .map(version -> new CoursDetail(cours, version))));
    }

    // ------------------------------------------------------------------ descriptif et diffusion

    @Override
    public Mono<CoursDetail> decrire(UUID coursId, DescriptifCommande c) {
        return modifier(coursId, (cours, v) -> v.decrire(c.titre(), c.description(), c.langue(), c.categorie(),
                c.niveau()));
    }

    @Override
    public Mono<CoursDetail> changerDiffusion(UUID coursId, ModeDiffusion diffusion) {
        return traduire(habilite(coursId).map(Habilite::cours).flatMap(cours -> derniere(coursId).flatMap(version -> {
            // Le mode se choisit avant la première publication : ensuite des apprenants peuvent
            // avoir acheté ou obtenu le cours sous le mode actuel.
            if (version.numero() != 1 || !version.modifiable()) {
                return Mono.<CoursDetail>error(new ViolationRegle("DIFFUSION_FIGEE",
                        "Le mode de diffusion ne change plus une fois le cours soumis à la revue."));
            }
            return depot.modifierCours(cours.changerDiffusion(diffusion))
                    .map(maj -> new CoursDetail(maj, version));
        })));
    }

    // ------------------------------------------------------------------ sections

    @Override
    public Mono<CoursDetail> ajouterSection(UUID coursId, String titre) {
        return modifier(coursId, (cours, v) -> v.ajouterSection(titre));
    }

    @Override
    public Mono<CoursDetail> renommerSection(UUID coursId, UUID sectionId, String titre) {
        return modifier(coursId, (cours, v) -> v.renommerSection(sectionId, titre));
    }

    @Override
    public Mono<CoursDetail> deplacerSection(UUID coursId, UUID sectionId, int position) {
        return modifier(coursId, (cours, v) -> v.deplacerSection(sectionId, position));
    }

    @Override
    public Mono<CoursDetail> supprimerSection(UUID coursId, UUID sectionId) {
        return modifier(coursId, (cours, v) -> v.supprimerSection(sectionId));
    }

    // ------------------------------------------------------------------ unités et contenus

    @Override
    public Mono<CoursDetail> ajouterUnite(UUID coursId, UUID sectionId, UniteCommande c) {
        return modifier(coursId, (cours, v) -> v.ajouterUnite(sectionId, description(cours, c)));
    }

    @Override
    public Mono<CoursDetail> modifierUnite(UUID coursId, UUID uniteId, UniteCommande c) {
        return modifier(coursId, (cours, v) -> v.modifierUnite(uniteId, description(cours, c)));
    }

    @Override
    public Mono<CoursDetail> deplacerUnite(UUID coursId, UUID uniteId, UUID sectionId, int position) {
        return modifier(coursId, (cours, v) -> v.deplacerUnite(uniteId, sectionId, position));
    }

    @Override
    public Mono<CoursDetail> supprimerUnite(UUID coursId, UUID uniteId) {
        return modifier(coursId, (cours, v) -> v.supprimerUnite(uniteId));
    }

    @Override
    public Mono<CoursDetail> definirContenu(UUID coursId, UUID uniteId, ContenuCommande c) {
        return traduire(Mono.fromCallable(() -> new Contenu(c.fichierId(), c.texte(), c.url()))
                .flatMap(contenu -> habilite(coursId).flatMap(h -> {
                    // Un fichier n'est accepté que s'il appartient à celui qui le dépose, dans le périmètre
                    // du cours : sinon on publierait en aperçu le fichier de quelqu'un d'autre.
                    Mono<Void> controle = contenu.fichierId() == null ? Mono.empty()
                            : fichiers.verifierDepot(contenu.fichierId(), h.acteurId(), h.cours().institutionId());
                    return controle.then(enregistrer(h.cours(), v -> v.definirContenu(uniteId, contenu)));
                })));
    }

    @Override
    public Mono<CoursDetail> retirerContenu(UUID coursId, UUID uniteId) {
        return modifier(coursId, (cours, v) -> v.definirContenu(uniteId, null));
    }

    // ------------------------------------------------------------------ soumission

    @Override
    public Mono<CoursDetail> soumettre(UUID coursId) {
        // BROUILLON ou REFUSE -> EN_REVUE, si la version est complète. La décision revient ensuite à
        // l'administrateur de la plateforme (cours public) ou de l'institution (cours de campus) :
        // voir ModerationService. Seul l'ÉTAT est enregistré, jamais la structure.
        // Dans la même transaction : l'état, la ligne d'historique et l'événement de revue (notifications).
        return traduire(habilite(coursId).flatMap(h -> derniere(coursId)
                .map(v -> v.soumettre(h.cours().diffusion().estPublic(), Instant.now()))
                .flatMap(depot::enregistrerEtat)
                .flatMap(version -> depot.enregistrerDecision(Decision.de(version, Decision.Type.SOUMISE, h.acteurId()))
                        .flatMap(decision -> evenements.publier(EvenementAPublier.de(REVUE_DEMANDEE,
                                "revue-demandee:" + decision.id(),
                                h.cours().institutionId(),
                                new RevueDemandee(coursId, version.numero(), h.cours().auteurId(),
                                        h.cours().institutionId(), h.cours().diffusion().name(), version.titre(),
                                        version.soumiseLe()))))
                        .thenReturn(new CoursDetail(h.cours(), version)))));
    }

    // ------------------------------------------------------------------ versions

    @Override
    public Mono<CoursDetail> creerNouvelleVersion(UUID coursId) {
        return traduire(habilite(coursId).map(Habilite::cours).flatMap(cours -> derniere(coursId)
                .map(VersionCours::nouvelleVersion)
                .flatMap(depot::insererVersion)
                .map(version -> new CoursDetail(cours, version))));
    }

    // ------------------------------------------------------------------ interne

    /** Charge la dernière version, applique la modification du domaine, l'enregistre. */
    private Mono<CoursDetail> modifier(UUID coursId, BiFunction<Cours, VersionCours, VersionCours> modification) {
        return traduire(habilite(coursId)
                .flatMap(h -> enregistrer(h.cours(), version -> modification.apply(h.cours(), version))));
    }

    private Mono<CoursDetail> enregistrer(Cours cours, java.util.function.UnaryOperator<VersionCours> modification) {
        return derniere(cours.id())
                .map(modification)
                .flatMap(depot::enregistrerVersion)
                .map(version -> new CoursDetail(cours, version));
    }

    private Mono<VersionCours> derniere(UUID coursId) {
        return depot.derniereVersion(coursId)
                .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Version introuvable.")));
    }

    /** Règle d'aperçu : un cours privé campus n'a pas d'aperçu public. */
    private static Unite.Description description(Cours cours, UniteCommande c) {
        if (c.apercu() && !cours.diffusion().estPublic()) {
            throw new ViolationRegle("APERCU_INTERDIT_CAMPUS", "Un cours privé campus n'a pas d'aperçu public.");
        }
        return new Unite.Description(c.titre(), c.type(), c.obligatoire(), c.telechargeable(), c.apercu(),
                c.nombreElements());
    }

    /**
     * Le cours existe ET l'utilisateur courant peut le modifier. Un cours qu'il n'a pas le droit de
     * voir est « introuvable » (404), jamais « interdit » : on ne révèle pas son existence.
     */
    private Mono<Habilite> habilite(UUID coursId) {
        return depot.trouverCours(coursId)
                .switchIfEmpty(Mono.error(CoursService::introuvable))
                .flatMap(cours -> cours.estDuCampus() ? habiliteCampus(cours) : habilitePublic(cours));
    }

    private Mono<Habilite> habilitePublic(Cours cours) {
        return contexte.utilisateur()
                .flatMap(moi -> cours.estDe(moi.id()) ? Mono.just(new Habilite(cours, moi.id()))
                        : Mono.error(introuvable()));
    }

    private Mono<Habilite> habiliteCampus(Cours cours) {
        return contexte.institution(RoleCampus.FORMATEUR, RoleCampus.ADMINISTRATEUR)
                // en-tête absent, non-membre ou rôle insuffisant : le cours reste introuvable
                .onErrorMap(ErreurApplication.class, e -> introuvable())
                .flatMap(ctx -> {
                    if (!ctx.institutionId().equals(cours.institutionId())) {
                        return Mono.error(introuvable());
                    }
                    if (cours.estDe(ctx.utilisateurId()) || ctx.a(RoleCampus.ADMINISTRATEUR)) {
                        return Mono.just(new Habilite(cours, ctx.utilisateurId()));
                    }
                    return Mono.error(new Erreurs.AccesRefuse("Seul l'auteur ou un administrateur peut modifier ce cours."));
                });
    }

    private static Erreurs.RessourceIntrouvable introuvable() {
        return new Erreurs.RessourceIntrouvable(COURS_INTROUVABLE);
    }

    private record Auteur(String utilisateurId, UUID institutionId) {
    }

    /** Cours contrôlé et utilisateur qui agit dessus (l'auteur, ou un administrateur du campus). */
    private record Habilite(Cours cours, String acteurId) {
    }
}
