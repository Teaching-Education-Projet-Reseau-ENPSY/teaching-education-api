package com.yowyob.teachingeducation.catalogue.application.service;

import static com.yowyob.teachingeducation.catalogue.application.service.Traductions.traduire;

import com.yowyob.teachingeducation.catalogue.application.evenement.CoFormateurAttribue;
import com.yowyob.teachingeducation.catalogue.application.evenement.CoFormateurRetire;
import com.yowyob.teachingeducation.catalogue.application.port.in.AttribuerCoursUseCase;
import com.yowyob.teachingeducation.catalogue.application.port.out.AttributionsRepositoryPort;
import com.yowyob.teachingeducation.catalogue.application.port.out.CoursRepositoryPort;
import com.yowyob.teachingeducation.catalogue.application.port.out.JournalPort;
import com.yowyob.teachingeducation.catalogue.domain.Attribution;
import com.yowyob.teachingeducation.catalogue.domain.ViolationRegle;
import com.yowyob.teachingeducation.shared.autorisation.application.port.in.GererAutorisationsUseCase;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.evenement.EvenementAPublier;
import com.yowyob.teachingeducation.shared.evenement.PublicationEvenements;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Co-formateurs (voir {@link AttribuerCoursUseCase}). Dans la même transaction : l'attribution ou son
 * retrait, l'événement pour M8 (droit {@code CO_FORMATEUR}) et le journal.
 */
@Service
@Transactional
public class AttributionService implements AttribuerCoursUseCase {

    static final String ATTRIBUE = "catalogue.co_formateur.attribue";
    static final String RETIRE = "catalogue.co_formateur.retire";

    private static final List<Action> TOUT = List.of(Action.values());
    private static final List<Action> EDITION = List.of(Action.CONSULTER, Action.EDITER, Action.NOUVELLE_VERSION);

    private final ContexteRequete contexte;
    private final AttributionsRepositoryPort attributions;
    private final GererAutorisationsUseCase autorisations;
    private final PublicationEvenements evenements;
    private final JournalPort journal;
    private final HabilitationCours habilitation;

    public AttributionService(ContexteRequete contexte, CoursRepositoryPort depot,
            AttributionsRepositoryPort attributions, GererAutorisationsUseCase autorisations,
            PublicationEvenements evenements, JournalPort journal) {
        this.contexte = contexte;
        this.attributions = attributions;
        this.autorisations = autorisations;
        this.evenements = evenements;
        this.journal = journal;
        this.habilitation = new HabilitationCours(contexte, depot, attributions);
    }

    @Override
    public Mono<Attribution> attribuer(UUID coursId, String coFormateurId) {
        return traduire(habilitation.gestionnaire(coursId).flatMap(a -> {
            Attribution nouvelle = Attribution.nouvelle(a.cours(), coFormateurId, a.acteurId(), Instant.now());
            Mono<Void> membre = a.cours().estDuCampus()
                    ? autorisations.rolesDans(nouvelle.coFormateurId(), a.cours().institutionId())
                            .defaultIfEmpty(java.util.Set.of())
                            .flatMap(roles -> roles.contains(RoleCampus.FORMATEUR)
                                    || roles.contains(RoleCampus.ADMINISTRATEUR) ? Mono.<Void>empty()
                                    : Mono.error(new ViolationRegle("CO_FORMATEUR_HORS_CAMPUS",
                                            "Le co-formateur d'un cours de campus doit être formateur de l'institution.")))
                    : Mono.empty();
            return membre.then(attributions.inserer(nouvelle))
                    .flatMap(x -> evenements.publier(EvenementAPublier.de(ATTRIBUE, "co-formateur-attribue:" + x.id(),
                                    x.institutionId(), new CoFormateurAttribue(x.id(), x.coursId(), x.institutionId(),
                                            x.coFormateurId(), x.attribueeLe())))
                            .then(journal.journaliser(a.acteurId(), "CATALOGUE_CO_FORMATEUR_ATTRIBUE", coursId,
                                    x.coFormateurId()))
                            .thenReturn(x));
        }));
    }

    @Override
    @Transactional(readOnly = true)
    public Flux<Attribution> coFormateurs(UUID coursId) {
        return traduire(habilitation.acteur(coursId)).flatMapMany(a -> attributions.actives(coursId));
    }

    @Override
    public Mono<Attribution> retirer(UUID coursId, String coFormateurId, String motif) {
        return traduire(habilitation.gestionnaire(coursId).flatMap(a -> attributions.active(coursId, coFormateurId)
                .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Aucune attribution active.")))
                .map(x -> x.retirer(a.acteurId(), motif, Instant.now()))
                .flatMap(attributions::enregistrerRetrait)
                .flatMap(x -> evenements.publier(EvenementAPublier.de(RETIRE, "co-formateur-retire:" + x.id(),
                                x.institutionId(), new CoFormateurRetire(x.id(), x.coursId(), x.institutionId(),
                                        x.coFormateurId(), x.motifRetrait(), x.retireeLe())))
                        .then(journal.journaliser(a.acteurId(), "CATALOGUE_CO_FORMATEUR_RETIRE", coursId,
                                x.coFormateurId()))
                        .thenReturn(x))));
    }

    @Override
    @Transactional(readOnly = true)
    public Flux<Attribution> mesAttributions() {
        return contexte.utilisateur().flatMapMany(moi -> attributions.activesDe(moi.id()));
    }

    @Override
    @Transactional(readOnly = true)
    public Mono<Permissions> permissions(UUID coursId) {
        return traduire(habilitation.acteur(coursId))
                .map(a -> new Permissions(coursId, a.role(), a.role() == Role.CO_FORMATEUR ? EDITION : TOUT));
    }
}
