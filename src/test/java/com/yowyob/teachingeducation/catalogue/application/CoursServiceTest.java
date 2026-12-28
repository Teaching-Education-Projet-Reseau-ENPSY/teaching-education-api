package com.yowyob.teachingeducation.catalogue.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.yowyob.teachingeducation.catalogue.application.port.in.GererCoursUseCase.ContenuCommande;
import com.yowyob.teachingeducation.catalogue.application.port.in.GererCoursUseCase.CoursDetail;
import com.yowyob.teachingeducation.catalogue.domain.EtatVersion;
import com.yowyob.teachingeducation.catalogue.domain.ModeDiffusion;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Édition, droits, soumission et versions, sur des faux ports en mémoire (CONVENTIONS §13). Les règles
 * métier elles-mêmes sont testées dans {@code catalogue.domain}.
 */
class CoursServiceTest extends CatalogueTestBase {

    // ------------------------------------------------------------------ cours public

    @Test
    void unAuteurCreeUnCoursPublicPuisLeConstruit() {
        CoursDetail cree = coursPublic("auteur1");
        assertThat(cree.cours().institutionId()).isNull();
        assertThat(cree.version().etat()).isEqualTo(EtatVersion.BROUILLON);

        UUID id = coursPublicComplet("auteur2");
        assertThat(depot.derniereVersion(id).block().elementsManquants()).isEmpty();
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
        UUID id = coursPublicEnRevue("auteur1");

        assertThatThrownBy(() -> connecte(service.ajouterSection(id, "Trop tard"), "auteur1").block())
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
        UUID id = coursPublicComplet("auteur1");

        CoursDetail gratuit = connecte(service.changerDiffusion(id, ModeDiffusion.PUBLIC_GRATUIT), "auteur1").block();
        assertThat(gratuit.cours().diffusion()).isEqualTo(ModeDiffusion.PUBLIC_GRATUIT);

        connecte(service.soumettre(id), "auteur1").block();
        assertThatThrownBy(() -> connecte(service.changerDiffusion(id, ModeDiffusion.PUBLIC_PAYANT), "auteur1").block())
                .isInstanceOfSatisfying(Erreurs.RegleMetier.class, e -> assertThat(e.code()).isEqualTo("DIFFUSION_FIGEE"));
    }

    // ------------------------------------------------------------------ soumission

    @Test
    void unCoursIncompletNePeutPasEtreSoumis() {
        UUID id = coursPublic("auteur1").cours().id();

        assertThatThrownBy(() -> connecte(service.soumettre(id), "auteur1").block())
                .isInstanceOfSatisfying(Erreurs.RegleMetier.class,
                        e -> assertThat(e.code()).isEqualTo("COURS_INCOMPLET"));
        assertThat(depot.derniereVersion(id).block().etat()).isEqualTo(EtatVersion.BROUILLON);
    }

    @Test
    void laSoumissionMetLaVersionEnRevueEtLaFige() {
        UUID id = coursPublicComplet("auteur1");

        CoursDetail soumis = connecte(service.soumettre(id), "auteur1").block();

        assertThat(soumis.version().etat()).isEqualTo(EtatVersion.EN_REVUE);
        assertThatThrownBy(() -> connecte(service.ajouterSection(id, "X"), "auteur1").block())
                .isInstanceOf(Erreurs.RegleMetier.class);
        // une version déjà soumise ne se soumet pas deux fois
        assertThatThrownBy(() -> connecte(service.soumettre(id), "auteur1").block())
                .isInstanceOfSatisfying(Erreurs.RegleMetier.class,
                        e -> assertThat(e.code()).isEqualTo("VERSION_NON_MODIFIABLE"));
    }

    @Test
    void seulLAuteurSoumetSonCours() {
        UUID id = coursPublicComplet("auteur1");

        assertThatThrownBy(() -> connecte(service.soumettre(id), "intrus").block())
                .isInstanceOf(Erreurs.RessourceIntrouvable.class);
        assertThat(depot.derniereVersion(id).block().etat()).isEqualTo(EtatVersion.BROUILLON);
    }

    @Test
    void laSoumissionNeToucheQueLEtatDeLaVersion() {
        UUID id = coursPublicComplet("auteur1");
        var avant = depot.derniereVersion(id).block();

        connecte(service.soumettre(id), "auteur1").block();

        var apres = depot.derniereVersion(id).block();
        assertThat(apres.sections()).isEqualTo(avant.sections());
        assertThat(apres.id()).isEqualTo(avant.id());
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
}
