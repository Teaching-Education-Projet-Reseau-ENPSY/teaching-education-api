package com.yowyob.teachingeducation.catalogue.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.yowyob.teachingeducation.catalogue.application.evenement.CoursPublie;
import com.yowyob.teachingeducation.catalogue.application.evenement.CoursRetire;
import com.yowyob.teachingeducation.catalogue.application.port.in.GererCoursUseCase.CoursDetail;
import com.yowyob.teachingeducation.catalogue.application.port.in.GererCoursUseCase.DescriptifCommande;
import com.yowyob.teachingeducation.catalogue.domain.EtatVersion;
import com.yowyob.teachingeducation.catalogue.domain.Niveau;
import com.yowyob.teachingeducation.catalogue.domain.RechercheCatalogue;
import com.yowyob.teachingeducation.catalogue.domain.VersionCours;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.evenement.EvenementAPublier;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Cycle de publication : publier, refuser, retirer ; droits ; événements et journal. */
class ModerationServiceTest extends CatalogueTestBase {

    // ------------------------------------------------------------------ files de modération

    @Test
    void laFileDeLaPlateformeNeContientQueLesCoursPublicsEnRevue() {
        UUID enRevue = coursPublicEnRevue("auteur1");
        coursPublicComplet("auteur2");   // brouillon : pas dans la file
        coursPublicPublie("auteur3");    // déjà publié : pas dans la file
        coursCampusEnRevue("formateur1"); // cours de campus : jamais dans la file de la plateforme

        var page = connecte(moderation.enRevue(PageDemandee.de(null, null)), "admin").block();

        assertThat(page.total()).isEqualTo(1);
        assertThat(page.elements()).extracting(r -> r.coursId()).containsExactly(enRevue);
    }

    @Test
    void laFileDeLaPlateformeEstReserveeAuxAdministrateurs() {
        assertThatThrownBy(() -> connecte(moderation.enRevue(PageDemandee.de(null, null)), "auteur1").block())
                .isInstanceOf(Erreurs.AccesRefuse.class);
    }

    @Test
    void laFileDeLInstitutionNeContientQueSesCours() {
        UUID chezA = coursCampusEnRevue("formateur1");
        autorisations.donner("admin-a", institutionA, RoleCampus.ADMINISTRATEUR);
        autorisations.donner("admin-b", institutionB, RoleCampus.ADMINISTRATEUR);

        var pageA = dans(moderation.enRevueDuCampus(PageDemandee.de(null, null)), "admin-a", institutionA).block();
        var pageB = dans(moderation.enRevueDuCampus(PageDemandee.de(null, null)), "admin-b", institutionB).block();

        assertThat(pageA.elements()).extracting(r -> r.coursId()).containsExactly(chezA);
        assertThat(pageB.elements()).isEmpty();
    }

    // ------------------------------------------------------------------ publication

    @Test
    void lAdministrateurExamineLaVersionEnRevueAvecSesContenus() {
        UUID id = coursPublicEnRevue("auteur1");

        CoursDetail d = connecte(moderation.examiner(id), "admin").block();

        assertThat(d.version().etat()).isEqualTo(EtatVersion.EN_REVUE);
        assertThat(d.version().sections().get(0).unites().get(0).contenu()).isNotNull();
    }

    @Test
    void publierRendLaFicheVisibleEtPublieLEvenement() {
        UUID id = coursPublicEnRevue("auteur1");
        UUID unite = depot.derniereVersion(id).block().sections().get(0).unites().get(0).id();

        CoursDetail publie = connecte(moderation.publier(id), "admin").block();

        assertThat(publie.version().etat()).isEqualTo(EtatVersion.PUBLIE);
        assertThat(publie.version().publieeLe()).isNotNull();
        assertThat(catalogue.fiche(id).block().version().titre()).isEqualTo("Réseaux IP");

        assertThat(evenements.de("catalogue.cours.publie")).hasSize(1);
        EvenementAPublier e = evenements.de("catalogue.cours.publie").get(0);
        assertThat(e.cleIdempotence()).isEqualTo("cours-publie:" + id + ":v1");
        assertThat(e.institutionId()).isNull();
        CoursPublie charge = (CoursPublie) e.charge();
        assertThat(charge.vendeurId()).isEqualTo("auteur1");
        assertThat(charge.version()).isEqualTo(1);
        assertThat(charge.unites()).extracting(CoursPublie.UnitePubliee::id).containsExactly(unite);

        assertThat(journal.lignes()).containsExactly("admin:CATALOGUE_COURS_PUBLIE:" + id);
    }

    @Test
    void ilFautUneVersionEnRevuePourPublier() {
        UUID brouillon = coursPublicComplet("auteur1");
        UUID publie = coursPublicPublie("auteur2");

        assertThatThrownBy(() -> connecte(moderation.publier(brouillon), "admin").block())
                .isInstanceOfSatisfying(Erreurs.RegleMetier.class,
                        e -> assertThat(e.code()).isEqualTo("TRANSITION_INTERDITE"));
        // publier deux fois : refusé, et aucun second événement
        assertThatThrownBy(() -> connecte(moderation.publier(publie), "admin").block())
                .isInstanceOf(Erreurs.RegleMetier.class);
        assertThat(evenements.de("catalogue.cours.publie")).hasSize(1);
    }

    @Test
    void personneNeDecideSansEtreAdministrateur() {
        UUID id = coursPublicEnRevue("auteur1");

        // l'auteur ne se publie pas lui-même, et ne voit pas qu'il y a une file de décision
        assertThatThrownBy(() -> connecte(moderation.publier(id), "auteur1").block())
                .isInstanceOf(Erreurs.RessourceIntrouvable.class);
        assertThatThrownBy(() -> connecte(moderation.examiner(id), "intrus").block())
                .isInstanceOf(Erreurs.RessourceIntrouvable.class);
        assertThat(depot.derniereVersion(id).block().etat()).isEqualTo(EtatVersion.EN_REVUE);
        assertThat(evenements.duCatalogue()).isEmpty();
        assertThat(evenements.de("catalogue.revue.decidee")).isEmpty();
        assertThat(journal.lignes()).isEmpty();
    }

    @Test
    void publierUneNouvelleVersionRemplaceLAncienneDansLaMemeOperation() {
        UUID id = coursPublicPublie("auteur1");
        connecte(service.creerNouvelleVersion(id), "auteur1").block();
        connecte(service.decrire(id, new DescriptifCommande("Réseaux IP, 2e édition", "Intro", "fr",
                "Informatique", Niveau.INTERMEDIAIRE)), "auteur1").block();
        connecte(service.soumettre(id), "auteur1").block();

        connecte(moderation.publier(id), "admin").block();

        var versions = depot.versionsDe(id);
        assertThat(versions).extracting(VersionCours::etat)
                .containsExactly(EtatVersion.REMPLACEE, EtatVersion.PUBLIE);
        assertThat(versions.stream().filter(v -> v.etat() == EtatVersion.PUBLIE)).hasSize(1);
        assertThat(catalogue.fiche(id).block().version().titre()).isEqualTo("Réseaux IP, 2e édition");
        assertThat(evenements.de("catalogue.cours.publie")).extracting(EvenementAPublier::cleIdempotence)
                .containsExactly("cours-publie:" + id + ":v1", "cours-publie:" + id + ":v2");
    }

    @Test
    void lAncienneVersionRestePubliqueTantQueLaNouvelleEstEnRevue() {
        UUID id = coursPublicPublie("auteur1");
        connecte(service.creerNouvelleVersion(id), "auteur1").block();
        connecte(service.soumettre(id), "auteur1").block();

        assertThat(catalogue.fiche(id).block().version().numero()).isEqualTo(1);
    }

    // ------------------------------------------------------------------ refus

    @Test
    void refuserExigeUnMotifEtNeChangeRienSansLui() {
        UUID id = coursPublicEnRevue("auteur1");

        assertThatThrownBy(() -> connecte(moderation.refuser(id, "  "), "admin").block())
                .isInstanceOfSatisfying(Erreurs.RegleMetier.class,
                        e -> assertThat(e.code()).isEqualTo("MOTIF_OBLIGATOIRE"));
        assertThat(depot.derniereVersion(id).block().etat()).isEqualTo(EtatVersion.EN_REVUE);
        assertThat(journal.lignes()).isEmpty();
    }

    @Test
    void unCoursRefuseSeCorrigeEtSeSoumetDeNouveau() {
        UUID id = coursPublicEnRevue("auteur1");

        CoursDetail refuse = connecte(moderation.refuser(id, "Contenu insuffisant"), "admin").block();

        assertThat(refuse.version().etat()).isEqualTo(EtatVersion.REFUSE);
        assertThat(refuse.version().motifDecision()).isEqualTo("Contenu insuffisant");
        assertThat(journal.lignes()).containsExactly("admin:CATALOGUE_COURS_REFUSE:" + id);
        assertThat(evenements.duCatalogue()).isEmpty();
        assertThatThrownBy(() -> catalogue.fiche(id).block()).isInstanceOf(Erreurs.RessourceIntrouvable.class);

        // l'auteur corrige (une section vide rend le cours incomplet), puis soumet de nouveau
        connecte(service.ajouterSection(id, "Complément"), "auteur1").block();
        assertThatThrownBy(() -> connecte(service.soumettre(id), "auteur1").block())
                .isInstanceOfSatisfying(Erreurs.RegleMetier.class, e -> assertThat(e.code()).isEqualTo("COURS_INCOMPLET"));
        UUID complement = depot.derniereVersion(id).block().sections().get(1).id();
        connecte(service.supprimerSection(id, complement), "auteur1").block();
        assertThat(connecte(service.soumettre(id), "auteur1").block().version().etat()).isEqualTo(EtatVersion.EN_REVUE);
    }

    // ------------------------------------------------------------------ retrait

    @Test
    void retirerSortLeCoursDuCatalogueEtPublieLEvenement() {
        UUID id = coursPublicPublie("auteur1");

        CoursDetail retire = connecte(moderation.retirer(id, "Contenu litigieux"), "admin").block();

        assertThat(retire.version().etat()).isEqualTo(EtatVersion.RETIRE);
        assertThatThrownBy(() -> catalogue.fiche(id).block()).isInstanceOf(Erreurs.RessourceIntrouvable.class);
        assertThat(catalogue.publiees(RechercheCatalogue.toutes(), PageDemandee.de(null, null)).block().total()).isZero();

        EvenementAPublier e = evenements.de("catalogue.cours.retire").get(0);
        assertThat(e.cleIdempotence()).isEqualTo("cours-retire:" + id + ":v1");
        assertThat(((CoursRetire) e.charge()).motif()).isEqualTo("Contenu litigieux");
        assertThat(journal.lignes()).contains("admin:CATALOGUE_COURS_RETIRE:" + id);
    }

    @Test
    void retirerExigeUnMotifEtUneVersionPubliee() {
        UUID publie = coursPublicPublie("auteur1");
        UUID enRevue = coursPublicEnRevue("auteur2");

        assertThatThrownBy(() -> connecte(moderation.retirer(publie, null), "admin").block())
                .isInstanceOfSatisfying(Erreurs.RegleMetier.class,
                        e -> assertThat(e.code()).isEqualTo("MOTIF_OBLIGATOIRE"));
        assertThat(depot.derniereVersion(publie).block().etat()).isEqualTo(EtatVersion.PUBLIE);
        assertThatThrownBy(() -> connecte(moderation.retirer(enRevue, "x"), "admin").block())
                .isInstanceOf(Erreurs.RessourceIntrouvable.class);
    }

    // ------------------------------------------------------------------ cours de campus

    @Test
    void lAdministrateurDeLInstitutionValideSesCoursDeCampus() {
        UUID id = coursCampusEnRevue("formateur1");
        autorisations.donner("admin-a", institutionA, RoleCampus.ADMINISTRATEUR);

        CoursDetail publie = dans(moderation.publier(id), "admin-a", institutionA).block();

        assertThat(publie.version().etat()).isEqualTo(EtatVersion.PUBLIE);
        // aucun événement : un cours de campus n'est jamais vendable (M7 ouvrirait une offre)
        assertThat(evenements.duCatalogue()).isEmpty();
        assertThat(journal.lignes()).contains("admin-a:CATALOGUE_COURS_PUBLIE:" + id);
        // un cours de campus publié reste hors du catalogue public
        assertThatThrownBy(() -> catalogue.fiche(id).block()).isInstanceOf(Erreurs.RessourceIntrouvable.class);
    }

    @Test
    void personneAutreQueLAdministrateurDeLInstitutionNeValideUnCoursDeCampus() {
        UUID id = coursCampusEnRevue("formateur1");
        autorisations.donner("admin-b", institutionB, RoleCampus.ADMINISTRATEUR);
        autorisations.donner("formateur2", institutionA, RoleCampus.FORMATEUR);

        // l'administrateur d'une autre institution, un simple formateur, l'administrateur de la
        // plateforme (aucun accord de support) et l'auteur lui-même : cours introuvable
        assertThatThrownBy(() -> dans(moderation.publier(id), "admin-b", institutionB).block())
                .isInstanceOf(Erreurs.RessourceIntrouvable.class);
        assertThatThrownBy(() -> dans(moderation.publier(id), "formateur2", institutionA).block())
                .isInstanceOf(Erreurs.RessourceIntrouvable.class);
        assertThatThrownBy(() -> dans(moderation.publier(id), "formateur1", institutionA).block())
                .isInstanceOf(Erreurs.RessourceIntrouvable.class);
        assertThatThrownBy(() -> connecte(moderation.publier(id), "admin").block())
                .isInstanceOf(Erreurs.RessourceIntrouvable.class);
        assertThat(depot.derniereVersion(id).block().etat()).isEqualTo(EtatVersion.EN_REVUE);
        assertThat(evenements.duCatalogue()).isEmpty();
        assertThat(evenements.de("catalogue.revue.decidee")).isEmpty();
    }
}
