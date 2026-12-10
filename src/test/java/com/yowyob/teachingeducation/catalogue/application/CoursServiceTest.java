package com.yowyob.teachingeducation.catalogue.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.yowyob.teachingeducation.catalogue.application.port.in.ConsulterCatalogueUseCase;
import com.yowyob.teachingeducation.catalogue.application.port.in.GererCoursUseCase.ContenuCommande;
import com.yowyob.teachingeducation.catalogue.application.port.in.GererCoursUseCase.CoursDetail;
import com.yowyob.teachingeducation.catalogue.application.port.in.GererCoursUseCase.CreerCoursCommande;
import com.yowyob.teachingeducation.catalogue.application.port.in.GererCoursUseCase.UniteCommande;
import com.yowyob.teachingeducation.catalogue.application.port.out.CoursRepositoryPort;
import com.yowyob.teachingeducation.catalogue.application.port.out.LienLecturePort;
import com.yowyob.teachingeducation.catalogue.application.service.CatalogueService;
import com.yowyob.teachingeducation.catalogue.application.service.CoursService;
import com.yowyob.teachingeducation.catalogue.domain.Cours;
import com.yowyob.teachingeducation.catalogue.domain.EtatVersion;
import com.yowyob.teachingeducation.catalogue.domain.ModeDiffusion;
import com.yowyob.teachingeducation.catalogue.domain.TypeUnite;
import com.yowyob.teachingeducation.catalogue.domain.VersionCours;
import com.yowyob.teachingeducation.shared.autorisation.application.port.in.GererAutorisationsUseCase;
import com.yowyob.teachingeducation.shared.autorisation.domain.Appartenance;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.autorisation.domain.RolePlateforme;
import com.yowyob.teachingeducation.shared.isolation.InstitutionCouranteFilter;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.util.context.Context;

/**
 * Droits et orchestration du module catalogue, sur des faux ports en mémoire (CONVENTIONS §13).
 * Les règles métier elles-mêmes sont testées dans {@code catalogue.domain}.
 */
class CoursServiceTest {

    private final UUID institutionA = UUID.randomUUID();
    private final UUID institutionB = UUID.randomUUID();
    private final FauxDepot depot = new FauxDepot();
    private final FausseAutorisation autorisations = new FausseAutorisation();
    private final CoursService service = new CoursService(new ContexteRequete(autorisations), depot);
    private final CatalogueService catalogue = new CatalogueService(depot, new FauxLiens());

    // ------------------------------------------------------------------ contexte de requête simulé

    private static <T> Mono<T> connecte(Mono<T> mono, String utilisateur) {
        Jwt jeton = Jwt.withTokenValue("jeton").header("alg", "none").subject(utilisateur).build();
        return mono.contextWrite(ReactiveSecurityContextHolder.withAuthentication(new JwtAuthenticationToken(jeton)));
    }

    private static <T> Mono<T> dans(Mono<T> mono, String utilisateur, UUID institution) {
        return connecte(mono, utilisateur)
                .contextWrite(Context.of(InstitutionCouranteFilter.CLE_CONTEXTE, institution.toString()));
    }

    private static CreerCoursCommande creation(ModeDiffusion diffusion) {
        return new CreerCoursCommande("Réseaux IP", "Intro", "fr", diffusion);
    }

    private static UniteCommande video(boolean apercu) {
        return new UniteCommande("Introduction", TypeUnite.VIDEO, true, false, apercu, 20);
    }

    private CoursDetail coursPublic(String auteur) {
        return connecte(service.creer(creation(ModeDiffusion.PUBLIC_PAYANT)), auteur).block();
    }

    private CoursDetail coursCampus(String auteur) {
        autorisations.donner(auteur, institutionA, RoleCampus.FORMATEUR);
        return dans(service.creer(creation(ModeDiffusion.PRIVE_CAMPUS)), auteur, institutionA).block();
    }

    // ------------------------------------------------------------------ cours public

    @Test
    void unAuteurCreeUnCoursPublicPuisLeConstruit() {
        CoursDetail cree = coursPublic("auteur1");
        assertThat(cree.cours().institutionId()).isNull();
        assertThat(cree.version().etat()).isEqualTo(EtatVersion.BROUILLON);

        UUID id = cree.cours().id();
        CoursDetail avecSection = connecte(service.ajouterSection(id, "Bases"), "auteur1").block();
        UUID section = avecSection.version().sections().get(0).id();
        CoursDetail avecUnite = connecte(service.ajouterUnite(id, section, video(true)), "auteur1").block();
        UUID unite = avecUnite.version().sections().get(0).unites().get(0).id();
        CoursDetail complet = connecte(
                service.definirContenu(id, unite, new ContenuCommande("fichier-1", null, null)), "auteur1").block();

        assertThat(complet.version().unite(unite).orElseThrow().contenu().fichierId()).isEqualTo("fichier-1");
        assertThat(complet.version().elementsManquants()).isEmpty();
    }

    @Test
    void unAutreUtilisateurNeVoitPasUnCoursPublicEnBrouillon() {
        UUID id = coursPublic("auteur1").cours().id();

        assertThatThrownBy(() -> connecte(service.consulter(id, null), "intrus").block())
                .isInstanceOf(Erreurs.RessourceIntrouvable.class);
        assertThatThrownBy(() -> connecte(service.ajouterSection(id, "X"), "intrus").block())
                .isInstanceOf(Erreurs.RessourceIntrouvable.class);
    }

    @Test
    void unCoursInconnuEstIntrouvable() {
        assertThatThrownBy(() -> connecte(service.consulter(UUID.randomUUID(), null), "auteur1").block())
                .isInstanceOf(Erreurs.RessourceIntrouvable.class);
    }

    @Test
    void uneViolationDuDomaineDevientUneErreurMetier422() {
        CoursDetail cree = coursPublic("auteur1");
        depot.forcer(cree.version().ajouterSection("S")); // état inchangé : brouillon
        depot.forcerEtat(cree.cours().id(), EtatVersion.EN_REVUE);

        assertThatThrownBy(() -> connecte(service.ajouterSection(cree.cours().id(), "Trop tard"), "auteur1").block())
                .isInstanceOfSatisfying(Erreurs.RegleMetier.class,
                        e -> assertThat(e.code()).isEqualTo("VERSION_NON_MODIFIABLE"));
    }

    @Test
    void uneSectionInconnueDonne404() {
        UUID id = coursPublic("auteur1").cours().id();
        assertThatThrownBy(() -> connecte(service.renommerSection(id, UUID.randomUUID(), "X"), "auteur1").block())
                .isInstanceOf(Erreurs.RessourceIntrouvable.class);
    }

    @Test
    void unContenuIncompatibleAvecLeTypeDonne400() {
        UUID id = coursPublic("auteur1").cours().id();
        UUID section = connecte(service.ajouterSection(id, "S"), "auteur1").block().version().sections().get(0).id();
        CoursDetail d = connecte(service.ajouterUnite(id, section, video(false)), "auteur1").block();
        UUID unite = d.version().sections().get(0).unites().get(0).id();

        assertThatThrownBy(() -> connecte(
                service.definirContenu(id, unite, new ContenuCommande(null, "un texte pour une vidéo", null)), "auteur1")
                .block()).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void leModeDeDiffusionSeFigeApresLaSoumission() {
        CoursDetail cree = coursPublic("auteur1");
        UUID id = cree.cours().id();

        CoursDetail gratuit = connecte(service.changerDiffusion(id, ModeDiffusion.PUBLIC_GRATUIT), "auteur1").block();
        assertThat(gratuit.cours().diffusion()).isEqualTo(ModeDiffusion.PUBLIC_GRATUIT);

        depot.forcerEtat(id, EtatVersion.EN_REVUE);
        assertThatThrownBy(() -> connecte(service.changerDiffusion(id, ModeDiffusion.PUBLIC_PAYANT), "auteur1").block())
                .isInstanceOfSatisfying(Erreurs.RegleMetier.class, e -> assertThat(e.code()).isEqualTo("DIFFUSION_FIGEE"));
    }

    // ------------------------------------------------------------------ cours de campus

    @Test
    void seulUnFormateurOuUnAdministrateurCreeUnCoursDeCampus() {
        autorisations.donner("etudiant1", institutionA, RoleCampus.ETUDIANT);

        assertThatThrownBy(() -> dans(service.creer(creation(ModeDiffusion.PRIVE_CAMPUS)), "etudiant1", institutionA)
                .block()).isInstanceOf(Erreurs.AccesRefuse.class);
        assertThatThrownBy(() -> connecte(service.creer(creation(ModeDiffusion.PRIVE_CAMPUS)), "etudiant1").block())
                .isInstanceOf(Erreurs.RequeteInvalide.class); // en-tête X-Institution-Id manquant
    }

    @Test
    void unCoursDeCampusEstRattacheALInstitutionDuContexte() {
        CoursDetail cree = coursCampus("formateur1");
        assertThat(cree.cours().institutionId()).isEqualTo(institutionA);
        assertThat(cree.cours().diffusion()).isEqualTo(ModeDiffusion.PRIVE_CAMPUS);
    }

    @Test
    void unCoursDeCampusEstIntrouvableDepuisUneAutreInstitution() {
        UUID id = coursCampus("formateur1").cours().id();
        autorisations.donner("admin-b", institutionB, RoleCampus.ADMINISTRATEUR);

        assertThatThrownBy(() -> dans(service.consulter(id, null), "admin-b", institutionB).block())
                .isInstanceOf(Erreurs.RessourceIntrouvable.class);
    }

    @Test
    void unCoursDeCampusEstIntrouvableSansInstitutionOuPourUnEtudiant() {
        UUID id = coursCampus("formateur1").cours().id();
        autorisations.donner("etudiant1", institutionA, RoleCampus.ETUDIANT);

        assertThatThrownBy(() -> connecte(service.consulter(id, null), "formateur1").block())
                .isInstanceOf(Erreurs.RessourceIntrouvable.class);
        assertThatThrownBy(() -> dans(service.consulter(id, null), "etudiant1", institutionA).block())
                .isInstanceOf(Erreurs.RessourceIntrouvable.class);
    }

    @Test
    void parmiLesFormateursSeulLAuteurOuUnAdministrateurModifie() {
        UUID id = coursCampus("formateur1").cours().id();
        autorisations.donner("formateur2", institutionA, RoleCampus.FORMATEUR);
        autorisations.donner("admin-a", institutionA, RoleCampus.ADMINISTRATEUR);

        assertThatThrownBy(() -> dans(service.ajouterSection(id, "X"), "formateur2", institutionA).block())
                .isInstanceOf(Erreurs.AccesRefuse.class);
        assertThat(dans(service.ajouterSection(id, "Par l'auteur"), "formateur1", institutionA).block()
                .version().sections()).hasSize(1);
        assertThat(dans(service.ajouterSection(id, "Par l'admin"), "admin-a", institutionA).block()
                .version().sections()).hasSize(2);
    }

    @Test
    void unCoursDeCampusNAPasDApercuPublic() {
        UUID id = coursCampus("formateur1").cours().id();
        UUID section = dans(service.ajouterSection(id, "S"), "formateur1", institutionA).block()
                .version().sections().get(0).id();

        assertThatThrownBy(() -> dans(service.ajouterUnite(id, section, video(true)), "formateur1", institutionA).block())
                .isInstanceOfSatisfying(Erreurs.RegleMetier.class,
                        e -> assertThat(e.code()).isEqualTo("APERCU_INTERDIT_CAMPUS"));
    }

    // ------------------------------------------------------------------ nouvelle version

    @Test
    void uneNouvelleVersionSeCreeDepuisLaVersionPublieeEtGardeLesUnites() {
        UUID id = coursPublicPublie("auteur1");
        UUID uniteV1 = depot.derniereVersion(id).block().sections().get(0).unites().get(0).id();

        CoursDetail v2 = connecte(service.creerNouvelleVersion(id), "auteur1").block();

        assertThat(v2.version().numero()).isEqualTo(2);
        assertThat(v2.version().etat()).isEqualTo(EtatVersion.BROUILLON);
        assertThat(v2.version().sections().get(0).unites().get(0).id()).isEqualTo(uniteV1);
        // la version publiée reste lisible
        assertThat(connecte(service.consulter(id, 1), "auteur1").block().version().etat()).isEqualTo(EtatVersion.PUBLIE);
        // une seule version ouverte à la fois
        assertThatThrownBy(() -> connecte(service.creerNouvelleVersion(id), "auteur1").block())
                .isInstanceOfSatisfying(Erreurs.RegleMetier.class,
                        e -> assertThat(e.code()).isEqualTo("VERSION_DEJA_EN_COURS"));
    }

    // ------------------------------------------------------------------ lecture publique

    @Test
    void laFichePubliqueNeMontreQueLesCoursPublicsPublies() {
        UUID publie = coursPublicPublie("auteur1");
        UUID brouillon = coursPublic("auteur2").cours().id();
        UUID campus = coursCampus("formateur1").cours().id();
        depot.forcerEtat(campus, EtatVersion.PUBLIE); // même publié, un cours privé ne sort jamais

        assertThat(catalogue.fiche(publie).block().version().numero()).isEqualTo(1);
        assertThatThrownBy(() -> catalogue.fiche(brouillon).block()).isInstanceOf(Erreurs.RessourceIntrouvable.class);
        assertThatThrownBy(() -> catalogue.fiche(campus).block()).isInstanceOf(Erreurs.RessourceIntrouvable.class);
        assertThatThrownBy(() -> catalogue.fiche(UUID.randomUUID()).block())
                .isInstanceOf(Erreurs.RessourceIntrouvable.class);
    }

    @Test
    void seuleUneUniteMarqueeApercuEstLisiblePubliquement() {
        UUID id = coursPublicAvecDeuxUnites("auteur1");
        VersionCours v = depot.derniereVersion(id).block();
        UUID libre = v.sections().get(0).unites().get(0).id();
        UUID payante = v.sections().get(0).unites().get(1).id();

        ConsulterCatalogueUseCase.ApercuUnite apercu = catalogue.apercu(id, libre).block();
        assertThat(apercu.texte()).isEqualTo("Bienvenue");
        assertThat(apercu.lienLecture()).isNull();
        assertThatThrownBy(() -> catalogue.apercu(id, payante).block()).isInstanceOf(Erreurs.RessourceIntrouvable.class);
        assertThatThrownBy(() -> catalogue.apercu(id, UUID.randomUUID()).block())
                .isInstanceOf(Erreurs.RessourceIntrouvable.class);
    }

    @Test
    void laFichePubliqueUtiliseLaVersionPublieeMemeSiUneNouvelleEstEnEdition() {
        UUID id = coursPublicPublie("auteur1");
        connecte(service.creerNouvelleVersion(id), "auteur1").block();

        assertThat(catalogue.fiche(id).block().version().numero()).isEqualTo(1);
    }

    // ------------------------------------------------------------------ fabrique de cours publiés

    /** Cours public complet dont la version 1 est publiée (modération simulée dans le faux dépôt). */
    private UUID coursPublicPublie(String auteur) {
        CoursDetail c = coursPublic(auteur);
        UUID id = c.cours().id();
        UUID section = connecte(service.ajouterSection(id, "Bases"), auteur).block().version().sections().get(0).id();
        CoursDetail d = connecte(service.ajouterUnite(id, section, video(false)), auteur).block();
        UUID unite = d.version().sections().get(0).unites().get(0).id();
        connecte(service.definirContenu(id, unite, new ContenuCommande("fichier-1", null, null)), auteur).block();
        depot.publier(id);
        return id;
    }

    /** Deux unités texte : la première en aperçu libre, la seconde payante. */
    private UUID coursPublicAvecDeuxUnites(String auteur) {
        UUID id = coursPublic(auteur).cours().id();
        UUID section = connecte(service.ajouterSection(id, "Bases"), auteur).block().version().sections().get(0).id();
        UniteCommande libre = new UniteCommande("Accueil", TypeUnite.TEXTE, true, false, true, null);
        UniteCommande payante = new UniteCommande("Chapitre 1", TypeUnite.TEXTE, true, false, false, null);
        connecte(service.ajouterUnite(id, section, libre), auteur).block();
        CoursDetail d = connecte(service.ajouterUnite(id, section, payante), auteur).block();
        UUID u1 = d.version().sections().get(0).unites().get(0).id();
        UUID u2 = d.version().sections().get(0).unites().get(1).id();
        connecte(service.definirContenu(id, u1, new ContenuCommande(null, "Bienvenue", null)), auteur).block();
        connecte(service.definirContenu(id, u2, new ContenuCommande(null, "Contenu payant", null)), auteur).block();
        depot.publier(id);
        return id;
    }

    // ------------------------------------------------------------------ faux ports

    private static final class FauxDepot implements CoursRepositoryPort {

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
            List<VersionCours> liste = versions.get(v.coursId());
            liste.replaceAll(existante -> existante.id().equals(v.id()) ? v : existante);
            return Mono.just(v);
        }

        @Override
        public Mono<VersionCours> derniereVersion(UUID coursId) {
            List<VersionCours> liste = versions.getOrDefault(coursId, List.of());
            return liste.stream().max((a, b) -> Integer.compare(a.numero(), b.numero())).map(Mono::just)
                    .orElse(Mono.empty());
        }

        @Override
        public Mono<VersionCours> version(UUID coursId, int numero) {
            return versions.getOrDefault(coursId, List.of()).stream().filter(v -> v.numero() == numero).findFirst()
                    .map(Mono::just).orElse(Mono.empty());
        }

        @Override
        public Mono<VersionCours> versionPubliee(UUID coursId) {
            return versions.getOrDefault(coursId, List.of()).stream()
                    .filter(v -> v.etat() == EtatVersion.PUBLIE).findFirst().map(Mono::just).orElse(Mono.empty());
        }

        /** Remplace la dernière version (pour préparer un état de test). */
        void forcer(VersionCours v) {
            enregistrerVersion(v).block();
        }

        /** Passe la dernière version à l'état donné, sans contrôle (la modération est hors périmètre ici). */
        void forcerEtat(UUID coursId, EtatVersion etat) {
            VersionCours v = derniereVersion(coursId).block();
            enregistrerVersion(new VersionCours(v.id(), v.coursId(), v.numero(), etat, v.titre(), v.description(),
                    v.langue(), v.sections(), v.motifDecision(), v.creeLe(),
                    etat == EtatVersion.PUBLIE ? Instant.now() : v.publieeLe())).block();
        }

        /** Soumission puis publication réelles du domaine (le cours doit être complet). */
        void publier(UUID coursId) {
            VersionCours v = derniereVersion(coursId).block();
            enregistrerVersion(v.soumettre().publier(Instant.now())).block();
        }
    }

    private static final class FauxLiens implements LienLecturePort {
        @Override
        public Mono<String> lienSigne(String fichierId) {
            return Mono.empty();
        }
    }

    private static final class FausseAutorisation implements GererAutorisationsUseCase {

        private final Map<String, Set<RoleCampus>> roles = new HashMap<>();

        void donner(String utilisateur, UUID institution, RoleCampus role) {
            roles.merge(utilisateur + "@" + institution, Set.of(role), (a, b) -> {
                Set<RoleCampus> union = new java.util.HashSet<>(a);
                union.addAll(b);
                return union;
            });
        }

        @Override
        public Mono<Set<RoleCampus>> rolesDans(String utilisateurId, UUID institutionId) {
            return Mono.just(roles.getOrDefault(utilisateurId + "@" + institutionId, Set.of()));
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
            return Mono.just(Set.of());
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
}
