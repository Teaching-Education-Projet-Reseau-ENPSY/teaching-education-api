package com.yowyob.teachingeducation.catalogue.application.service;

import static com.yowyob.teachingeducation.catalogue.application.service.Traductions.traduire;

import com.yowyob.teachingeducation.catalogue.application.port.in.HistoriqueUniteUseCase;
import com.yowyob.teachingeducation.catalogue.application.port.out.AttributionsRepositoryPort;
import com.yowyob.teachingeducation.catalogue.application.port.out.CoursRepositoryPort;
import com.yowyob.teachingeducation.catalogue.application.port.out.NotesUnitesPort;
import com.yowyob.teachingeducation.catalogue.domain.Unite;
import com.yowyob.teachingeducation.catalogue.domain.VersionCours;
import com.yowyob.teachingeducation.catalogue.domain.ViolationRegle;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Historique et notes de version d'une unité (voir {@link HistoriqueUniteUseCase}). */
@Service
@Transactional
public class HistoriqueUniteService implements HistoriqueUniteUseCase {

    private final CoursRepositoryPort depot;
    private final NotesUnitesPort notes;
    private final HabilitationCours habilitation;

    public HistoriqueUniteService(ContexteRequete contexte, CoursRepositoryPort depot,
            AttributionsRepositoryPort attributions, NotesUnitesPort notes) {
        this.depot = depot;
        this.notes = notes;
        this.habilitation = new HabilitationCours(contexte, depot, attributions);
    }

    @Override
    public Mono<EntreeHistorique> noter(UUID coursId, UUID uniteId, String note) {
        String texte = note == null ? "" : note.strip();
        return traduire(Mono.fromRunnable(() -> {
                    if (texte.isEmpty() || texte.length() > NOTE_MAX) {
                        throw new ViolationRegle("NOTE_INVALIDE", "La note de version fait de 1 à " + NOTE_MAX
                                + " caractères.");
                    }
                })
                .then(habilitation.acteur(coursId))
                .flatMap(a -> depot.derniereVersion(coursId).flatMap(v -> {
                    if (!v.etat().modifiable()) {
                        return Mono.error(new ViolationRegle("VERSION_NON_MODIFIABLE",
                                "La version " + v.numero() + " est figée : créez la version suivante."));
                    }
                    if (v.unite(uniteId).isEmpty()) {
                        return Mono.error(new Erreurs.RessourceIntrouvable("Unité introuvable."));
                    }
                    Instant maintenant = Instant.now();
                    return notes.ecrire(v.id(), uniteId, texte, a.acteurId(), maintenant)
                            .then(historique(coursId, uniteId, a))
                            .map(h -> h.get(h.size() - 1));
                })));
    }

    @Override
    @Transactional(readOnly = true)
    public Mono<List<EntreeHistorique>> historique(UUID coursId, UUID uniteId) {
        return traduire(habilitation.acteur(coursId).flatMap(a -> historique(coursId, uniteId, a)));
    }

    private Mono<List<EntreeHistorique>> historique(UUID coursId, UUID uniteId, HabilitationCours.Acteur a) {
        Mono<Map<UUID, NotesUnitesPort.Note>> parVersion = notes.notes(uniteId)
                .collectMap(NotesUnitesPort.Note::versionId, Function.identity());
        Mono<List<VersionCours>> versions = depot.derniereVersion(coursId)
                .flatMapMany(derniere -> Flux.range(1, derniere.numero()).concatMap(n -> depot.version(coursId, n)))
                .collectList();
        return Mono.zip(versions, parVersion).flatMap(t -> {
            List<EntreeHistorique> entrees = new ArrayList<>();
            Optional<Unite> precedente = Optional.empty();
            for (VersionCours v : t.getT1()) {
                Optional<Unite> u = v.unite(uniteId);
                if (u.isEmpty()) {
                    continue;
                }
                boolean modifiee = precedente.map(p -> !memeContenu(p, u.get())).orElse(true);
                NotesUnitesPort.Note n = t.getT2().get(v.id());
                entrees.add(new EntreeHistorique(v.numero(), v.etat(), v.creeLe(), v.publieeLe(), modifiee,
                        n == null ? null : n.note(), n == null ? null : n.par(), n == null ? null : n.le()));
                precedente = u;
            }
            return entrees.isEmpty() ? Mono.error(new Erreurs.RessourceIntrouvable("Unité introuvable."))
                    : Mono.just(List.copyOf(entrees));
        });
    }

    /** Même description et même contenu ; la position dans le plan ne compte pas. */
    private static boolean memeContenu(Unite a, Unite b) {
        return a.titre().equals(b.titre()) && a.type() == b.type() && a.obligatoire() == b.obligatoire()
                && a.telechargeable() == b.telechargeable() && a.apercu() == b.apercu()
                && java.util.Objects.equals(a.nombreElements(), b.nombreElements())
                && java.util.Objects.equals(a.contenu(), b.contenu());
    }
}
