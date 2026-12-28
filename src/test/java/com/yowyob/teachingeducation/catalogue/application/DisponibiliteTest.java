package com.yowyob.teachingeducation.catalogue.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.yowyob.teachingeducation.catalogue.application.port.in.ConsulterCatalogueUseCase.Disponibilite;
import com.yowyob.teachingeducation.catalogue.application.port.in.ConsulterCatalogueUseCase.StatutUnite;
import com.yowyob.teachingeducation.catalogue.application.service.UnitesService;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Disponibilité d'une unité publique (TE-09-11). */
class DisponibiliteTest extends CatalogueTestBase {

    private final UnitesService unites = new UnitesService(depot);

    @Test
    void uneUniteEnLigneEstDisponibleEtUneOffreAncienneEstSignalee() {
        UUID coursId = coursPublicPublie("auteur1");
        UUID unite = unites.unitesDuCours(coursId).blockFirst().uniteId();

        Disponibilite d = catalogue.disponibilite(coursId, unite, null).block();
        assertThat(d.statut()).isEqualTo(StatutUnite.DISPONIBLE);
        assertThat(d.versionEnLigne()).isEqualTo(1);
        assertThat(d.aJour()).isTrue();
        assertThat(catalogue.disponibilite(coursId, unite, 3).block().aJour()).isFalse();
    }

    @Test
    void uneFormationRetireeRendSesUnitesIndisponibles() {
        UUID coursId = coursPublicPublie("auteur1");
        UUID unite = unites.unitesDuCours(coursId).blockFirst().uniteId();
        connecte(moderation.retirer(coursId, "Signalement"), "admin").block();

        Disponibilite d = catalogue.disponibilite(coursId, unite, 1).block();
        assertThat(d.statut()).isEqualTo(StatutUnite.RETIREE);
        assertThat(d.versionEnLigne()).isNull();
        assertThat(d.aJour()).isFalse();
    }

    @Test
    void uneUniteInconnueOuDUnAutreCoursEstIntrouvable() {
        UUID coursId = coursPublicPublie("auteur1");
        UUID autre = coursPublicPublie("auteur2");
        UUID unite = unites.unitesDuCours(coursId).blockFirst().uniteId();

        assertThatThrownBy(() -> catalogue.disponibilite(autre, unite, null).block())
                .isInstanceOf(Erreurs.RessourceIntrouvable.class);
        assertThatThrownBy(() -> catalogue.disponibilite(coursId, UUID.randomUUID(), null).block())
                .isInstanceOf(Erreurs.RessourceIntrouvable.class);
    }
}
