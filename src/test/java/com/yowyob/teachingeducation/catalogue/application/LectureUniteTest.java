package com.yowyob.teachingeducation.catalogue.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.yowyob.teachingeducation.catalogue.application.port.in.LireUniteUseCase.UniteLue;
import com.yowyob.teachingeducation.catalogue.application.port.out.DroitsLecturePort;
import com.yowyob.teachingeducation.catalogue.application.service.LectureUniteService;
import com.yowyob.teachingeducation.catalogue.application.service.UnitesService;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

/** Lecture d'une unité : décision de M8, contenu de la dernière version publiée, lien signé. */
class LectureUniteTest extends CatalogueTestBase {

    private final Set<UUID> autorisees = new HashSet<>();
    private final DroitsLecturePort droits = uniteId -> autorisees.contains(uniteId)
            ? Mono.empty() : Mono.just("AUCUN_DROIT_ACTIF");
    private final LectureUniteService lecture = new LectureUniteService(droits, depot, fichiers);
    private final UnitesService unites = new UnitesService(depot);

    private UUID premiereUnite(UUID coursId) {
        return unites.unitesDuCours(coursId).blockFirst().uniteId();
    }

    @Test
    void unDetenteurLitLeContenuAvecUnLienSigne() {
        UUID coursId = coursPublicPublie("auteur1");
        UUID unite = premiereUnite(coursId);
        autorisees.add(unite);

        UniteLue lue = lecture.lire(unite).block();

        assertThat(lue.coursId()).isEqualTo(coursId);
        assertThat(lue.version()).isEqualTo(1);
        assertThat(lue.fichierId()).isNotNull();
        assertThat(lue.lienLecture()).startsWith("https://fichiers.test/");
    }

    @Test
    void sansDroitLeMotifDeM8EstRenvoye() {
        UUID unite = premiereUnite(coursPublicPublie("auteur1"));

        assertThatThrownBy(() -> lecture.lire(unite).block()).isInstanceOfSatisfying(Erreurs.AccesRefuse.class,
                e -> assertThat(e.code()).isEqualTo("AUCUN_DROIT_ACTIF"));
    }

    @Test
    void unBrouillonNEstNiLisibleNiConnuDesAutresModules() {
        UUID coursId = coursPublicComplet("auteur1");
        UUID unite = depot.derniereVersion(coursId).block().sections().get(0).unites().get(0).id();
        autorisees.add(unite);

        assertThat(unites.trouverUnite(unite).block()).isNull();
        assertThat(unites.unitesDuCours(coursId).collectList().block()).isEmpty();
        assertThatThrownBy(() -> lecture.lire(unite).block()).isInstanceOf(Erreurs.RessourceIntrouvable.class);
    }
}
