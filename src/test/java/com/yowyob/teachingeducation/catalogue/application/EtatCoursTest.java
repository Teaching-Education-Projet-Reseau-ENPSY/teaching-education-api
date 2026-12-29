package com.yowyob.teachingeducation.catalogue.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.yowyob.teachingeducation.catalogue.application.port.in.ConsulterEtatCoursUseCase.Etat;
import com.yowyob.teachingeducation.catalogue.application.port.in.ConsulterEtatCoursUseCase.EtatCours;
import com.yowyob.teachingeducation.catalogue.application.service.UnitesService;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** État d'un cours donné aux autres modules (M4 : cours d'un programme). */
class EtatCoursTest extends CatalogueTestBase {

    private final UnitesService unites = new UnitesService(depot);

    @Test
    void unCoursInconnuOuJamaisPublieNeRepondRien() {
        assertThat(unites.etatDuCours(null).block()).isNull();
        assertThat(unites.etatDuCours(UUID.randomUUID()).block()).isNull();
        assertThat(unites.etatDuCours(coursPublicEnRevue("auteur1")).block()).isNull();
    }

    @Test
    void unCoursDeCampusPublieDonneSonInstitution() {
        UUID coursId = coursCampusEnRevue("formateur1");
        autorisations.donner("adminA", institutionA, RoleCampus.ADMINISTRATEUR);
        dans(moderation.publier(coursId), "adminA", institutionA).block();

        EtatCours etat = unites.etatDuCours(coursId).block();
        assertThat(etat).isEqualTo(new EtatCours(coursId, institutionA, Etat.PUBLIE, 1));
        assertThat(etat.publie()).isTrue();
    }

    @Test
    void unCoursRetireLeDitJusquALaPublicationDUneVersionCorrigee() {
        UUID coursId = coursPublicPublie("auteur1");
        connecte(moderation.retirer(coursId, "Signalement"), "admin").block();
        assertThat(unites.etatDuCours(coursId).block()).isEqualTo(new EtatCours(coursId, null, Etat.RETIRE, 1));
        // unitesDuCours, lui, répond toujours
        assertThat(unites.unitesDuCours(coursId).collectList().block()).isNotEmpty();

        connecte(service.creerNouvelleVersion(coursId), "auteur1").block();
        assertThat(unites.etatDuCours(coursId).block().publie()).isFalse();

        connecte(service.soumettre(coursId), "auteur1").block();
        connecte(moderation.publier(coursId), "admin").block();
        assertThat(unites.etatDuCours(coursId).block()).isEqualTo(new EtatCours(coursId, null, Etat.PUBLIE, 2));
    }

    @Test
    void uneNouvelleVersionEnPreparationNeRetirePasLeCours() {
        UUID coursId = coursPublicPublie("auteur1");
        connecte(service.creerNouvelleVersion(coursId), "auteur1").block();

        assertThat(unites.etatDuCours(coursId).block()).isEqualTo(new EtatCours(coursId, null, Etat.PUBLIE, 1));
    }
}
