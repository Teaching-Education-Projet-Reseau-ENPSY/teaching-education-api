package com.yowyob.teachingeducation.catalogue.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.yowyob.teachingeducation.catalogue.application.port.in.AttribuerCoursUseCase.Action;
import com.yowyob.teachingeducation.catalogue.application.port.in.AttribuerCoursUseCase.Permissions;
import com.yowyob.teachingeducation.catalogue.application.port.in.AttribuerCoursUseCase.Role;
import com.yowyob.teachingeducation.catalogue.application.service.AttributionService;
import com.yowyob.teachingeducation.catalogue.domain.Attribution;
import com.yowyob.teachingeducation.catalogue.domain.ModeDiffusion;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Co-formateur (CU38) : édite et versionne, sans diffusion ni soumission ; retrait définitif. */
class AttributionTest extends CatalogueTestBase {

    private final AttributionService attribution =
            new AttributionService(contexte, depot, attributions, autorisations, evenements, journal);

    @Test
    void leCoFormateurEditeMaisNeSoumetPasNiNeChangeLaDiffusion() {
        UUID id = coursPublic("auteur1").cours().id();
        Attribution a = connecte(attribution.attribuer(id, "co-1"), "auteur1").block();

        connecte(service.ajouterSection(id, "Chapitre du co-formateur"), "co-1").block();
        assertThat(connecte(service.consulter(id, null), "co-1").block().version().sections())
                .extracting(s -> s.titre()).contains("Chapitre du co-formateur");
        assertThatThrownBy(() -> connecte(service.soumettre(id), "co-1").block())
                .isInstanceOfSatisfying(Erreurs.AccesRefuse.class, e -> assertThat(e.code()).isEqualTo("CO_FORMATEUR_LIMITE"));
        assertThatThrownBy(() -> connecte(service.changerDiffusion(id, ModeDiffusion.PUBLIC_GRATUIT), "co-1").block())
                .isInstanceOf(Erreurs.AccesRefuse.class);
        assertThatThrownBy(() -> connecte(attribution.attribuer(id, "co-2"), "co-1").block())
                .isInstanceOf(Erreurs.AccesRefuse.class);

        Permissions p = connecte(attribution.permissions(id), "co-1").block();
        assertThat(p.role()).isEqualTo(Role.CO_FORMATEUR);
        assertThat(p.actions()).containsExactly(Action.CONSULTER, Action.EDITER, Action.NOUVELLE_VERSION);
        assertThat(evenements.de("catalogue.co_formateur.attribue")).singleElement()
                .satisfies(e -> assertThat(e.cleIdempotence()).isEqualTo("co-formateur-attribue:" + a.id()));
    }

    @Test
    void leRetraitCoupeLEditionEtSePublie() {
        UUID id = coursPublic("auteur1").cours().id();
        connecte(attribution.attribuer(id, "co-1"), "auteur1").block();

        Attribution retiree = connecte(attribution.retirer(id, "co-1", "Fin de mission"), "auteur1").block();

        assertThat(retiree.active()).isFalse();
        assertThatThrownBy(() -> connecte(service.ajouterSection(id, "Trop tard"), "co-1").block())
                .isInstanceOf(Erreurs.RessourceIntrouvable.class);
        assertThat(evenements.de("catalogue.co_formateur.retire")).hasSize(1);
        assertThatThrownBy(() -> connecte(attribution.retirer(id, "co-1", null), "auteur1").block())
                .isInstanceOf(Erreurs.RessourceIntrouvable.class);
        assertThat(connecte(attribution.mesAttributions().collectList(), "co-1").block()).isEmpty();
    }

    @Test
    void lAuteurNePeutPasEtreSonPropreCoFormateurEtUnInconnuNeVoitRien() {
        UUID id = coursPublic("auteur1").cours().id();

        assertThatThrownBy(() -> connecte(attribution.attribuer(id, "auteur1"), "auteur1").block())
                .isInstanceOfSatisfying(Erreurs.RegleMetier.class,
                        e -> assertThat(e.code()).isEqualTo("CO_FORMATEUR_EST_AUTEUR"));
        assertThatThrownBy(() -> connecte(attribution.permissions(id), "intrus").block())
                .isInstanceOf(Erreurs.RessourceIntrouvable.class);
    }

    @Test
    void unCoursDeCampusNeSAttribueQuAUnFormateurDeLInstitution() {
        UUID id = coursCampus("formateur1").cours().id();

        assertThatThrownBy(() -> dans(attribution.attribuer(id, "externe"), "formateur1", institutionA).block())
                .isInstanceOfSatisfying(Erreurs.RegleMetier.class,
                        e -> assertThat(e.code()).isEqualTo("CO_FORMATEUR_HORS_CAMPUS"));

        autorisations.donner("formateur2", institutionA, RoleCampus.FORMATEUR);
        dans(attribution.attribuer(id, "formateur2"), "formateur1", institutionA).block();
        dans(service.ajouterSection(id, "Ajout"), "formateur2", institutionA).block();
        assertThat(dans(attribution.permissions(id), "formateur2", institutionA).block().role())
                .isEqualTo(Role.CO_FORMATEUR);
    }
}
