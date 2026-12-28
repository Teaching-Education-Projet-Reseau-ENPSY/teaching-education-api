package com.yowyob.teachingeducation.catalogue.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.yowyob.teachingeducation.catalogue.application.port.in.GererCoursUseCase.CoursDetail;
import com.yowyob.teachingeducation.catalogue.application.service.LiensLectureService;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Liens de lecture de la consultation et de l'examen : un par fichier, dans le périmètre du cours. */
class LiensLectureTest extends CatalogueTestBase {

    private final LiensLectureService liens = new LiensLectureService(fichiers);

    @Test
    void leModerateurObtientUnLienParFichierDUnCoursPublic() {
        UUID id = coursPublicEnRevue("auteur1");
        CoursDetail examen = connecte(moderation.examiner(id), "admin").block();
        UUID unite = examen.version().sections().get(0).unites().get(0).id();

        assertThat(liens.liensDeLecture(examen).block()).containsOnlyKeys(unite);
    }

    @Test
    void lAdministrateurDuCampusOuvreLesFichiersDeCampus() {
        UUID id = coursCampusEnRevue("formateur1");
        autorisations.donner("admin-a", institutionA, RoleCampus.ADMINISTRATEUR);
        CoursDetail examen = dans(moderation.examiner(id), "admin-a", institutionA).block();

        assertThat(liens.liensDeLecture(examen).block()).hasSize(1)
                .allSatisfy((u, url) -> assertThat(url).startsWith("https://fichiers.test/"));
    }

    @Test
    void unCoursSansFichierNADonneAucunLien() {
        CoursDetail brouillon = coursPublic("auteur1");

        assertThat(liens.liensDeLecture(brouillon).block()).isEmpty();
    }
}
