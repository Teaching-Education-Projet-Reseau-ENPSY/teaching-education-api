package com.yowyob.teachingeducation.catalogue.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.yowyob.teachingeducation.catalogue.application.port.in.PrevisualiserCoursUseCase;
import com.yowyob.teachingeducation.catalogue.application.port.in.PrevisualiserCoursUseCase.Previsualisation;
import com.yowyob.teachingeducation.catalogue.application.port.in.PrevisualiserCoursUseCase.Rendu;
import com.yowyob.teachingeducation.catalogue.application.port.out.PrevisualisationsPort;
import com.yowyob.teachingeducation.catalogue.application.service.LiensLectureService;
import com.yowyob.teachingeducation.catalogue.application.service.PrevisualisationService;
import com.yowyob.teachingeducation.catalogue.domain.EtatVersion;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Prévisualisation sans publication (TE-08-13). */
class PrevisualisationTest extends CatalogueTestBase {

    private record Stocke(UUID id, String empreinte, UUID coursId, int numero, String creePar, Instant creeLe,
            Instant expireLe) {
    }

    private final Map<String, Stocke> stockes = new HashMap<>();
    private final PrevisualisationsPort port = new PrevisualisationsPort() {
        @Override
        public Mono<Void> enregistrer(UUID id, String empreinte, UUID coursId, int numero, String creePar,
                Instant creeLe, Instant expireLe) {
            stockes.put(empreinte, new Stocke(id, empreinte, coursId, numero, creePar, creeLe, expireLe));
            return Mono.empty();
        }

        @Override
        public Mono<Lien> valide(String empreinte, Instant maintenant) {
            return Mono.justOrEmpty(stockes.get(empreinte)).filter(l -> l.expireLe().isAfter(maintenant))
                    .map(l -> new Lien(l.coursId(), l.numero(), l.expireLe()));
        }

        @Override
        public Flux<LienActif> actifs(UUID coursId, Instant maintenant) {
            return Flux.fromIterable(stockes.values())
                    .filter(l -> l.coursId().equals(coursId) && l.expireLe().isAfter(maintenant))
                    .sort(Comparator.comparing(Stocke::creeLe).reversed())
                    .map(l -> new LienActif(l.id(), l.numero(), l.creePar(), l.creeLe(), l.expireLe()));
        }

        @Override
        public Mono<Boolean> supprimer(UUID id, UUID coursId) {
            return Mono.just(stockes.values().removeIf(l -> l.id().equals(id) && l.coursId().equals(coursId)));
        }

        @Override
        public Mono<Long> purgerExpires(Instant maintenant) {
            long avant = stockes.size();
            stockes.values().removeIf(l -> !l.expireLe().isAfter(maintenant));
            return Mono.just(avant - stockes.size());
        }
    };
    private final PrevisualisationService previsualisation = new PrevisualisationService(contexte, depot,
            attributions, port, new LiensLectureService(fichiers), journal);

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
    void lEquipeListeEtRevoqueUnLienEtLesLiensExpiresSontSupprimes() {
        UUID id = coursPublicComplet("auteur1");
        // un lien expiré d'un autre cours, supprimé à la prochaine création
        stockes.put("ancienne", new Stocke(UUID.randomUUID(), "ancienne", UUID.randomUUID(), 1, "x",
                Instant.now().minusSeconds(8 * 24 * 3600), Instant.now().minusSeconds(3600)));
        Previsualisation premier = connecte(previsualisation.creer(id), "auteur1").block();
        Previsualisation second = connecte(previsualisation.creer(id), "auteur1").block();
        assertThat(stockes).doesNotContainKey("ancienne");

        assertThat(connecte(previsualisation.liens(id).collectList(), "auteur1").block())
                .extracting(PrevisualiserCoursUseCase.LienPrevisualisation::id)
                .containsExactlyInAnyOrder(premier.id(), second.id());
        assertThatThrownBy(() -> connecte(previsualisation.liens(id).collectList(), "intrus").block())
                .isInstanceOf(Erreurs.RessourceIntrouvable.class);

        connecte(previsualisation.revoquer(id, premier.id()), "auteur1").block();
        assertThatThrownBy(() -> previsualisation.consulter(premier.jeton()).block())
                .isInstanceOf(Erreurs.RessourceIntrouvable.class);
        assertThat(previsualisation.consulter(second.jeton()).block()).isNotNull();
        assertThat(journal.lignes()).contains("auteur1:PREVISUALISATION_REVOQUEE:" + id);
        // déjà révoqué, ou lien d'un autre cours : introuvable
        assertThatThrownBy(() -> connecte(previsualisation.revoquer(id, premier.id()), "auteur1").block())
                .isInstanceOf(Erreurs.RessourceIntrouvable.class);
        UUID autre = coursPublicComplet("auteur1");
        assertThatThrownBy(() -> connecte(previsualisation.revoquer(autre, second.id()), "auteur1").block())
                .isInstanceOf(Erreurs.RessourceIntrouvable.class);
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
