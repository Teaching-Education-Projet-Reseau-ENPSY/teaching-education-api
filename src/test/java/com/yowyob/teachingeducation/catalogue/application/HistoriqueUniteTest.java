package com.yowyob.teachingeducation.catalogue.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.yowyob.teachingeducation.catalogue.application.port.in.GererCoursUseCase.UniteCommande;
import com.yowyob.teachingeducation.catalogue.application.port.in.HistoriqueUniteUseCase.EntreeHistorique;
import com.yowyob.teachingeducation.catalogue.application.port.out.NotesUnitesPort;
import com.yowyob.teachingeducation.catalogue.application.service.HistoriqueUniteService;
import com.yowyob.teachingeducation.catalogue.domain.EtatVersion;
import com.yowyob.teachingeducation.catalogue.domain.TypeUnite;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Versions datées d'une unité et notes de version (TE-08-11). */
class HistoriqueUniteTest extends CatalogueTestBase {

    private final List<Object[]> lignes = new ArrayList<>();
    private final NotesUnitesPort notes = new NotesUnitesPort() {
        @Override
        public Mono<Void> ecrire(UUID versionId, UUID uniteId, String note, String par, Instant le) {
            lignes.removeIf(l -> l[0].equals(versionId) && l[1].equals(uniteId));
            lignes.add(new Object[] {versionId, uniteId, note, par, le});
            return Mono.empty();
        }

        @Override
        public Flux<Note> notes(UUID uniteId) {
            return Flux.fromStream(lignes.stream().filter(l -> l[1].equals(uniteId))
                    .map(l -> new Note((UUID) l[0], (String) l[2], (String) l[3], (Instant) l[4])));
        }
    };
    private final HistoriqueUniteService historique = new HistoriqueUniteService(contexte, depot, attributions, notes);

    @Test
    void laVersionSuivanteDUneUniteEstDateeEtNotee() {
        UUID id = coursPublicPublie("auteur1");
        UUID unite = depot.versionPubliee(id).block().sections().get(0).unites().get(0).id();

        assertThatThrownBy(() -> connecte(historique.noter(id, unite, "Trop tôt"), "auteur1").block())
                .isInstanceOfSatisfying(Erreurs.RegleMetier.class,
                        e -> assertThat(e.code()).isEqualTo("VERSION_NON_MODIFIABLE"));

        connecte(service.creerNouvelleVersion(id), "auteur1").block();
        connecte(service.modifierUnite(id, unite, new UniteCommande("Introduction révisée", TypeUnite.VIDEO, true,
                false, true, 25)), "auteur1").block();
        EntreeHistorique e = connecte(historique.noter(id, unite, "Nouvelle prise de vue"), "auteur1").block();

        assertThat(e.version()).isEqualTo(2);
        assertThat(e.note()).isEqualTo("Nouvelle prise de vue");
        List<EntreeHistorique> h = connecte(historique.historique(id, unite), "auteur1").block();
        assertThat(h).extracting(EntreeHistorique::version).containsExactly(1, 2);
        assertThat(h.get(0).etat()).isEqualTo(EtatVersion.PUBLIE);
        assertThat(h.get(0).publieeLe()).isNotNull();
        assertThat(h).extracting(EntreeHistorique::modifiee).containsExactly(true, true);
    }

    @Test
    void uneUniteInchangeeEstSignaleeEtUnInconnuNeVoitRien() {
        UUID id = coursPublicPublie("auteur1");
        UUID unite = depot.versionPubliee(id).block().sections().get(0).unites().get(0).id();
        connecte(service.creerNouvelleVersion(id), "auteur1").block();

        assertThat(connecte(historique.historique(id, unite), "auteur1").block())
                .extracting(EntreeHistorique::modifiee).containsExactly(true, false);
        assertThatThrownBy(() -> connecte(historique.historique(id, unite), "intrus").block())
                .isInstanceOf(Erreurs.RessourceIntrouvable.class);
        assertThatThrownBy(() -> connecte(historique.noter(id, unite, " "), "auteur1").block())
                .isInstanceOfSatisfying(Erreurs.RegleMetier.class, e -> assertThat(e.code()).isEqualTo("NOTE_INVALIDE"));
    }
}
