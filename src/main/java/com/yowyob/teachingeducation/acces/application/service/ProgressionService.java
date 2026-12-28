package com.yowyob.teachingeducation.acces.application.service;

import com.yowyob.teachingeducation.acces.application.port.in.LireSuiviInterneUseCase;
import com.yowyob.teachingeducation.acces.application.port.in.SuivreProgressionUseCase;
import com.yowyob.teachingeducation.acces.application.port.in.VerifierLectureUseCase;
import com.yowyob.teachingeducation.acces.application.port.out.DroitAccesRepositoryPort;
import com.yowyob.teachingeducation.acces.application.port.out.PrixUnitesPort;
import com.yowyob.teachingeducation.acces.application.port.out.ProgressionRepositoryPort;
import com.yowyob.teachingeducation.acces.application.port.out.StructureUnitesPort;
import com.yowyob.teachingeducation.acces.application.port.out.StructureUnitesPort.StructureUnite;
import com.yowyob.teachingeducation.acces.domain.CalculProgression;
import com.yowyob.teachingeducation.acces.domain.DroitAcces;
import com.yowyob.teachingeducation.acces.domain.OrigineDroit;
import com.yowyob.teachingeducation.acces.domain.ProgressionUnite;
import com.yowyob.teachingeducation.acces.domain.TypeCible;
import com.yowyob.teachingeducation.acces.domain.UniteProgressee;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Progression par unité et par achat (modèle mathématique, section 7). */
@Service
public class ProgressionService implements SuivreProgressionUseCase, LireSuiviInterneUseCase {

    private final VerifierLectureUseCase lecture;
    private final StructureUnitesPort structure;
    private final PrixUnitesPort prix;
    private final ProgressionRepositoryPort progressions;
    private final DroitAccesRepositoryPort droits;
    private final Clock horloge;

    public ProgressionService(VerifierLectureUseCase lecture, StructureUnitesPort structure, PrixUnitesPort prix,
            ProgressionRepositoryPort progressions, DroitAccesRepositoryPort droits, Clock horloge) {
        this.lecture = lecture;
        this.structure = structure;
        this.prix = prix;
        this.progressions = progressions;
        this.droits = droits;
        this.horloge = horloge;
    }

    @Override
    public Mono<ProgressionUniteVue> consommer(String utilisateurId, String uniteId, Collection<Integer> elements) {
        return lireAutorise(uniteId)
                .flatMap(unite -> {
                    // Valide les numéros (IllegalArgumentException, donc 400) avant d'écrire.
                    ProgressionUnite.vide(unite.nombreElements()).avecElements(elements);
                    return progressions.noterElements(utilisateurId, uniteId, elements, horloge.instant())
                            .then(vue(utilisateurId, unite));
                });
    }

    @Override
    public Mono<ProgressionUniteVue> telecharger(String utilisateurId, String uniteId, boolean accord) {
        if (!accord) {
            return Mono.error(new Erreurs.RequeteInvalide("ACCORD_REQUIS",
                    "Le téléchargement exige l'accord explicite de l'apprenant."));
        }
        return lireAutorise(uniteId)
                .flatMap(unite -> unite.telechargeable()
                        ? progressions.noterTelechargement(utilisateurId, uniteId, horloge.instant())
                                .then(vue(utilisateurId, unite))
                        : Mono.error(new Erreurs.RegleMetier("UNITE_NON_TELECHARGEABLE", "Cette unité n'est pas téléchargeable.")));
    }

    @Override
    public Mono<ProgressionUniteVue> progressionUnite(String utilisateurId, String uniteId) {
        return structure.unite(uniteId)
                .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Unité introuvable.")))
                .flatMap(unite -> vue(utilisateurId, unite));
    }

    @Override
    public Mono<SuiviUnite> suivi(String utilisateurId, String uniteId) {
        Instant maintenant = horloge.instant();
        return structure.unite(uniteId).flatMap(unite -> Mono.zip(
                droits.droitsActifsPourUnite(utilisateurId, uniteId, unite.coursId()).any(d -> d.actifA(maintenant)),
                etat(utilisateurId, unite).map(ProgressionUnite::ratio))
                .map(t -> new SuiviUnite(uniteId, t.getT1(), t.getT2())));
    }

    @Override
    public Flux<AchatVue> mesAchats(String utilisateurId) {
        return droits.nonRevoquesDe(utilisateurId)
                .filter(d -> d.origine() == OrigineDroit.ACHAT)
                .collectList()
                .flatMapMany(liste -> {
                    Map<String, List<DroitAcces>> parAchat = new LinkedHashMap<>();
                    liste.forEach(d -> parAchat.computeIfAbsent(d.referenceOrigine(), k -> new java.util.ArrayList<>())
                            .add(d));
                    return Flux.fromIterable(parAchat.entrySet())
                            .concatMap(e -> achat(utilisateurId, e.getKey(), e.getValue()));
                })
                .sort(Comparator.comparing(AchatVue::depuis).reversed());
    }

    private Mono<AchatVue> achat(String utilisateurId, String achatId, List<DroitAcces> droitsAchat) {
        Instant depuis = droitsAchat.stream().map(DroitAcces::debut).min(Comparator.naturalOrder()).orElseThrow();
        return Flux.fromIterable(droitsAchat)
                .concatMap(this::unitesDuDroit)
                .distinct(StructureUnite::uniteId)
                .collectList()
                .flatMap(unites -> {
                    if (unites.isEmpty()) {
                        return Mono.just(new AchatVue(achatId, List.of(), BigDecimal.ZERO.setScale(6), depuis));
                    }
                    List<String> ids = unites.stream().map(StructureUnite::uniteId).toList();
                    return prix.prixDe(ids).flatMap(prixParUnite -> Flux.fromIterable(unites)
                                    .concatMap(u -> etat(utilisateurId, u).map(p -> new UniteProgressee(
                                            prixParUnite.getOrDefault(u.uniteId(), 0L), p.ratio())))
                                    .collectList())
                            .map(liste -> new AchatVue(achatId, ids, CalculProgression.moyennePonderee(liste), depuis));
                });
    }

    /** Un droit sur une unité vaut cette unité ; un droit sur un cours vaut ses unités obligatoires. */
    private Flux<StructureUnite> unitesDuDroit(DroitAcces droit) {
        return droit.cibleType() == TypeCible.UNITE
                ? structure.unite(droit.cibleId()).flux()
                : structure.unitesDuCours(droit.cibleId()).filter(StructureUnite::obligatoire);
    }

    private Mono<StructureUnite> lireAutorise(String uniteId) {
        return lecture.verifier(uniteId)
                .flatMap(decision -> decision.autorisee()
                        ? structure.unite(uniteId)
                                .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Unité introuvable.")))
                        : Mono.error(new Erreurs.AccesRefuse()));
    }

    private Mono<ProgressionUnite> etat(String utilisateurId, StructureUnite unite) {
        return progressions.lire(utilisateurId, unite.uniteId()).map(e -> {
            ProgressionUnite p = e.elementsConsommes().isEmpty()
                    ? ProgressionUnite.vide(unite.nombreElements())
                    : ProgressionUnite.vide(unite.nombreElements()).avecElements(e.elementsConsommes());
            return e.telechargee() ? p.apresTelechargement() : p;
        });
    }

    private Mono<ProgressionUniteVue> vue(String utilisateurId, StructureUnite unite) {
        return etat(utilisateurId, unite).map(p -> new ProgressionUniteVue(unite.uniteId(), p.nombreElements(),
                p.elementsConsommes(), p.telechargee(), p.ratio()));
    }
}
