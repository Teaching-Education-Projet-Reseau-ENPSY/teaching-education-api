package com.yowyob.teachingeducation.catalogue.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.yowyob.teachingeducation.catalogue.application.port.in.ConsulterCatalogueUseCase.ApercuUnite;
import com.yowyob.teachingeducation.catalogue.application.port.in.GererCoursUseCase.ContenuCommande;
import com.yowyob.teachingeducation.catalogue.application.port.in.GererCoursUseCase.CoursDetail;
import com.yowyob.teachingeducation.catalogue.application.port.in.GererCoursUseCase.UniteCommande;
import com.yowyob.teachingeducation.catalogue.domain.EtatVersion;
import com.yowyob.teachingeducation.catalogue.domain.RechercheCatalogue;
import com.yowyob.teachingeducation.catalogue.domain.TypeUnite;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Lecture publique : seul ce qui est public ET publié est visible. */
class CatalogueServiceTest extends CatalogueTestBase {

    @Test
    void laFichePubliqueNeMontreQueLesCoursPublicsPublies() {
        UUID publie = coursPublicPublie("auteur1");
        UUID brouillon = coursPublic("auteur2").cours().id();
        UUID enRevue = coursPublicEnRevue("auteur3");
        UUID campus = coursCampus("formateur1").cours().id();
        depot.forcerEtat(campus, EtatVersion.PUBLIE); // même publié, un cours privé ne sort jamais

        assertThat(catalogue.fiche(publie).block().version().numero()).isEqualTo(1);
        for (UUID invisible : new UUID[] {brouillon, enRevue, campus, UUID.randomUUID()}) {
            assertThatThrownBy(() -> catalogue.fiche(invisible).block()).isInstanceOf(Erreurs.RessourceIntrouvable.class);
        }
    }

    @Test
    void laFichePubliqueUtiliseLaVersionPublieeMemeSiUneNouvelleEstEnEdition() {
        UUID id = coursPublicPublie("auteur1");
        connecte(service.creerNouvelleVersion(id), "auteur1").block();

        assertThat(catalogue.fiche(id).block().version().numero()).isEqualTo(1);
    }

    @Test
    void seuleUneUniteMarqueeApercuEstLisiblePubliquement() {
        UUID id = coursPublicAvecDeuxUnites("auteur1");
        var v = depot.derniereVersion(id).block();
        UUID libre = v.sections().get(0).unites().get(0).id();
        UUID payante = v.sections().get(0).unites().get(1).id();

        ApercuUnite apercu = catalogue.apercu(id, libre).block();
        assertThat(apercu.texte()).isEqualTo("Bienvenue");
        assertThat(apercu.lienLecture()).isNull();
        assertThatThrownBy(() -> catalogue.apercu(id, payante).block()).isInstanceOf(Erreurs.RessourceIntrouvable.class);
        assertThatThrownBy(() -> catalogue.apercu(id, UUID.randomUUID()).block())
                .isInstanceOf(Erreurs.RessourceIntrouvable.class);
    }

    @Test
    void laListePubliqueNeContientQueLesCoursPublicsPublies() {
        UUID publie = coursPublicPublie("auteur1");
        coursPublicEnRevue("auteur2");
        coursPublic("auteur3");
        UUID campus = coursCampus("formateur1").cours().id();
        depot.forcerEtat(campus, EtatVersion.PUBLIE);

        var page = catalogue.publiees(RechercheCatalogue.toutes(), PageDemandee.de(null, null)).block();

        assertThat(page.total()).isEqualTo(1);
        assertThat(page.elements()).extracting(r -> r.coursId()).containsExactly(publie);
    }

    /** Deux unités texte : la première en aperçu libre, la seconde payante ; cours publié. */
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
        connecte(service.soumettre(id), auteur).block();
        connecte(moderation.publier(id), "admin").block();
        return id;
    }
}
