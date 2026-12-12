package com.yowyob.teachingeducation.catalogue.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.yowyob.teachingeducation.catalogue.application.port.in.ConsulterCatalogueUseCase.ApercuUnite;
import com.yowyob.teachingeducation.catalogue.application.port.in.GererCoursUseCase.ContenuCommande;
import com.yowyob.teachingeducation.catalogue.application.port.in.GererCoursUseCase.CoursDetail;
import com.yowyob.teachingeducation.catalogue.application.port.in.GererCoursUseCase.CreerCoursCommande;
import com.yowyob.teachingeducation.catalogue.domain.FiltreEdition;
import com.yowyob.teachingeducation.catalogue.domain.ModeDiffusion;
import com.yowyob.teachingeducation.catalogue.domain.Niveau;
import com.yowyob.teachingeducation.catalogue.domain.RechercheCatalogue;
import com.yowyob.teachingeducation.catalogue.domain.VersionCours;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Dépôt des fichiers (façade M9), verrou optimiste, recherche publique, « mes cours » et cours du campus. */
class CoursFichiersEtListesTest extends CatalogueTestBase {

    // ------------------------------------------------------------------ fichiers

    private UUID[] coursAvecUneVideo(String auteur) {
        UUID id = coursPublic(auteur).cours().id();
        UUID section = connecte(service.ajouterSection(id, "Bases"), auteur).block().version().sections().get(0).id();
        CoursDetail d = connecte(service.ajouterUnite(id, section, video(true)), auteur).block();
        return new UUID[] {id, d.version().sections().get(0).unites().get(0).id()};
    }

    @Test
    void onNeDeposePasLeFichierDeQuelquUnDAutre() {
        UUID[] cu = coursAvecUneVideo("auteur1");
        UUID fichierDAutrui = fichiers.public_("auteur2");

        assertThatThrownBy(() -> connecte(service.definirContenu(cu[0], cu[1],
                new ContenuCommande(fichierDAutrui, null, null)), "auteur1").block())
                .isInstanceOfSatisfying(Erreurs.RegleMetier.class, e -> assertThat(e.code()).isEqualTo("FICHIER_REFUSE"));
        assertThat(depot.derniereVersion(cu[0]).block().unite(cu[1]).orElseThrow().contenu()).isNull();
    }

    @Test
    void unFichierDeCampusNeSeDeposePasDansUnCoursPublic() {
        UUID[] cu = coursAvecUneVideo("auteur1");
        UUID fichierCampus = fichiers.campus("auteur1", institutionA);

        assertThatThrownBy(() -> connecte(service.definirContenu(cu[0], cu[1],
                new ContenuCommande(fichierCampus, null, null)), "auteur1").block())
                .isInstanceOfSatisfying(Erreurs.RegleMetier.class, e -> assertThat(e.code()).isEqualTo("FICHIER_REFUSE"));
    }

    @Test
    void lApercuDUnFichierPublicDonneUnLienDeLecture() {
        UUID[] cu = coursAvecUneVideo("auteur1");
        UUID fichier = fichiers.public_("auteur1");
        connecte(service.definirContenu(cu[0], cu[1], new ContenuCommande(fichier, null, null)), "auteur1").block();
        connecte(service.soumettre(cu[0]), "auteur1").block();
        connecte(moderation.publier(cu[0]), "admin").block();

        ApercuUnite apercu = catalogue.apercu(cu[0], cu[1]).block();
        assertThat(apercu.lienLecture()).isEqualTo("https://fichiers.test/" + fichier);
    }

    // ------------------------------------------------------------------ verrou optimiste

    @Test
    void uneModificationFondeeSurUneRevisionDepasseeDonne409() {
        UUID id = coursPublic("auteur1").cours().id();
        VersionCours lue = depot.derniereVersion(id).block();
        connecte(service.ajouterSection(id, "Première"), "auteur1").block(); // révision suivante

        assertThatThrownBy(() -> depot.enregistrerVersion(lue.ajouterSection("Seconde"))
                .transform(m -> connecte(m, "auteur1")).block())
                .isInstanceOf(org.springframework.dao.OptimisticLockingFailureException.class);
    }

    // ------------------------------------------------------------------ recherche publique

    @Test
    void laRechercheFiltreParMotsClesLangueEtDiffusion() {
        UUID reseaux = coursPublicPublie("auteur1"); // « Réseaux IP », fr, payant
        UUID anglais = publier("auteur2", new CreerCoursCommande("Cloud basics", "Intro", "en", ModeDiffusion.PUBLIC_GRATUIT,
                "Cloud", Niveau.AVANCE));

        assertThat(ids(new RechercheCatalogue("réseaux", null, null))).containsExactly(reseaux);
        assertThat(ids(new RechercheCatalogue(null, "en", null))).containsExactly(anglais);
        assertThat(ids(new RechercheCatalogue(null, null, ModeDiffusion.PUBLIC_PAYANT))).containsExactly(reseaux);
        assertThat(ids(new RechercheCatalogue("cuisine", null, null))).isEmpty();
    }

    @Test
    void laRechercheRefuseLeModePriveCampus() {
        assertThatThrownBy(() -> new RechercheCatalogue(null, null, ModeDiffusion.PRIVE_CAMPUS))
                .isInstanceOf(IllegalArgumentException.class);
    }

    // ------------------------------------------------------------------ mes cours, cours du campus

    @Test
    void mesCoursNeMontreQueMesCoursPublics() {
        UUID mien = coursPublic("auteur1").cours().id();
        coursPublic("auteur2");
        coursCampus("auteur1");

        var page = connecte(service.mesCours(FiltreEdition.aucun(), PageDemandee.de(null, null)), "auteur1").block();
        assertThat(page.elements()).extracting(r -> r.coursId()).containsExactly(mien);
    }

    @Test
    void lesCoursDuCampusSelonLeRole() {
        UUID duFormateur = coursCampus("formateur1").cours().id();
        UUID dUnAutre = coursCampus("formateur2").cours().id();
        autorisations.donner("admin-a", institutionA, RoleCampus.ADMINISTRATEUR);
        autorisations.donner("admin-b", institutionB, RoleCampus.ADMINISTRATEUR);

        assertThat(dans(service.coursDuCampus(FiltreEdition.aucun(), PageDemandee.de(null, null)), "formateur1", institutionA).block()
                .elements()).extracting(r -> r.coursId()).containsExactly(duFormateur);
        assertThat(dans(service.coursDuCampus(FiltreEdition.aucun(), PageDemandee.de(null, null)), "admin-a", institutionA).block()
                .elements()).extracting(r -> r.coursId()).containsExactlyInAnyOrder(duFormateur, dUnAutre);
        assertThat(dans(service.coursDuCampus(FiltreEdition.aucun(), PageDemandee.de(null, null)), "admin-b", institutionB).block()
                .total()).isZero();
    }

    // ------------------------------------------------------------------ aides

    private UUID publier(String auteur, CreerCoursCommande creation) {
        UUID id = connecte(service.creer(creation), auteur).block().cours().id();
        UUID section = connecte(service.ajouterSection(id, "S"), auteur).block().version().sections().get(0).id();
        CoursDetail d = connecte(service.ajouterUnite(id, section, video(false)), auteur).block();
        UUID unite = d.version().sections().get(0).unites().get(0).id();
        connecte(service.definirContenu(id, unite, new ContenuCommande(fichiers.public_(auteur), null, null)), auteur)
                .block();
        connecte(service.soumettre(id), auteur).block();
        connecte(moderation.publier(id), "admin").block();
        return id;
    }

    private java.util.List<UUID> ids(RechercheCatalogue criteres) {
        return catalogue.publiees(criteres, PageDemandee.de(null, null)).block().elements().stream()
                .map(r -> r.coursId()).toList();
    }
}
