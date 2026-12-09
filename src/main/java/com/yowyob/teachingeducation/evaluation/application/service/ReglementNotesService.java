package com.yowyob.teachingeducation.evaluation.application.service;

import com.yowyob.teachingeducation.evaluation.application.port.in.GererReglementsNotesUseCase;
import com.yowyob.teachingeducation.evaluation.application.port.out.ReglementNotesRepositoryPort;
import com.yowyob.teachingeducation.evaluation.domain.ReglementNotes;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import java.util.UUID;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
public class ReglementNotesService implements GererReglementsNotesUseCase {

    private final ContexteRequete contexte;
    private final ReglementNotesRepositoryPort reglements;

    public ReglementNotesService(ContexteRequete contexte, ReglementNotesRepositoryPort reglements) {
        this.contexte = contexte;
        this.reglements = reglements;
    }

    @Override
    public Mono<ReglementNotes> creerVersion(CreerReglementCommande commande) {
        return contexte.institution(RoleCampus.FORMATEUR, RoleCampus.ADMINISTRATEUR)
                .flatMap(ctx -> reglements.trouverDernier(commande.programmeVersionId(), ctx.institutionId())
                        .map(dernier -> dernier.version() + 1)
                        .defaultIfEmpty(1)
                        .map(version -> ReglementNotes.nouveau(
                                ctx.institutionId(),
                                commande.programmeVersionId(),
                                version,
                                commande.seuilValidation(),
                                commande.compensationAutorisee(),
                                commande.regleRattrapage(),
                                commande.absenceNonJustifieeVautZero(),
                                ctx.utilisateurId()))
                        .flatMap(reglements::enregistrer));
    }

    @Override
    public Mono<PageReponse<ReglementNotes>> listerVersions(UUID programmeVersionId, PageDemandee page) {
        return contexte.institution()
                .flatMap(ctx -> PageReponse.de(
                        reglements.listerParProgramme(programmeVersionId, ctx.institutionId(), page),
                        reglements.compterParProgramme(programmeVersionId, ctx.institutionId()),
                        page));
    }

    @Override
    public Mono<ReglementNotes> consulter(UUID reglementId) {
        return contexte.institution()
                .flatMap(ctx -> reglements.trouver(reglementId, ctx.institutionId()))
                .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Règlement de notes introuvable.")));
    }
}
