package com.yowyob.teachingeducation.catalogue.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.yowyob.teachingeducation.catalogue.application.port.in.PrevisualiserCoursUseCase.Previsualisation;
import com.yowyob.teachingeducation.catalogue.application.port.in.PrevisualiserCoursUseCase.Rendu;
import com.yowyob.teachingeducation.catalogue.application.port.out.PrevisualisationsPort;
import com.yowyob.teachingeducation.catalogue.application.service.LiensLectureService;
import com.yowyob.teachingeducation.catalogue.application.service.PrevisualisationService;
import com.yowyob.teachingeducation.catalogue.domain.EtatVersion;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

/** Prévisualisation sans publication (TE-08-13). */
class PrevisualisationTest extends CatalogueTestBase {

    private final Map<String, PrevisualisationsPort.Lien> stockes = new HashMap<>();
    private final PrevisualisationsPort port = new PrevisualisationsPort() {
        @Override
        public Mono<Void> enregistrer(String empreinte, UUID coursId, int numero, String creePar, Instant creeLe,
                Instant expireLe) {
            stockes.put(empreinte, new Lien(coursId, numero, expireLe));
            return Mono.empty();
        }

        @Override
        public Mono<Lien> valide(String empreinte, Instant maintenant) {
            return Mono.justOrEmpty(stockes.get(empreinte)).filter(l -> l.expireLe().isAfter(maintenant));
        }
    };
    private final PrevisualisationService previsualisation =
            new PrevisualisationService(contexte, depot, attributions, port, new LiensLectureService(fichiers));

    @Test
    void unBrouillonSePrevisualiseSansCompteAvecSesLiensDeLecture() {
        UUID id = coursPublicComplet("auteur1");
        Previsualisation p = connecte(previsualisation.creer(id), "auteur1").block();

        Rendu r = previsualisation.consulter(p.jeton()).block();

        assertThat(r.detail().version().etat()).isEqualTo(EtatVersion.BROUILLON);
        assertThat(r.liens()).hasSize(1);
        assertThat(stockes).doesNotContainKey(p.jeton());
        assertThat(p.expireLe()).isAfter(Instant.now().plusSeconds(6 * 24 * 3600));
    }

    @Test
    void unInconnuNeCreePasDeLienEtUnJetonFauxEstIntrouvable() {
        UUID id = coursPublicComplet("auteur1");

        assertThatThrownBy(() -> connecte(previsualisation.creer(id), "intrus").block())
                .isInstanceOf(Erreurs.RessourceIntrouvable.class);
        assertThatThrownBy(() -> previsualisation.consulter("faux").block())
                .isInstanceOf(Erreurs.RessourceIntrouvable.class);
    }
}
