package com.yowyob.teachingeducation.evaluation.application.service;

import com.yowyob.teachingeducation.evaluation.application.port.in.GererReferentielAcademiqueUseCase;
import com.yowyob.teachingeducation.evaluation.application.port.out.StructureAcademiquePort;
import com.yowyob.teachingeducation.evaluation.domain.StructureSemestre;
import com.yowyob.teachingeducation.plateforme.application.port.in.JournaliserUseCase;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Mono;

@Service
public class ReferentielAcademiqueService implements GererReferentielAcademiqueUseCase {

    private final ContexteRequete contexte;
    private final StructureAcademiquePort structurePort;
    private final JournaliserUseCase journal;
    private final ResultatBulletinService resultats;

    public ReferentielAcademiqueService(
            ContexteRequete contexte,
            StructureAcademiquePort structurePort,
            JournaliserUseCase journal,
            ResultatBulletinService resultats) {
        this.contexte = contexte;
        this.structurePort = structurePort;
        this.journal = journal;
        this.resultats = resultats;
    }

    @Override
    @Transactional
    public Mono<StructureSemestre> cloturerSemestre(UUID semestreId) {
        return contexte.institution(RoleCampus.FORMATEUR, RoleCampus.ADMINISTRATEUR)
                .flatMap(ctx -> structurePort.trouverSemestreParId(semestreId, ctx.institutionId())
                        .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Semestre introuvable.")))
                        .flatMap(existant -> {
                            if (existant.cloture()) {
                                return Mono.just(existant);
                            }
                            return structurePort.cloturerSemestre(semestreId, ctx.institutionId())
                                    .flatMap(cloture -> journal.journaliser(
                                                    ctx.utilisateurId(),
                                                    "SEMESTRE_CLOTURE",
                                                    semestreId.toString(),
                                                    "Clôture du semestre " + cloture.libelle()
                                                            + " (institution " + ctx.institutionId() + ")",
                                                    null)
                                            .then(resultats.publierResultatsDuSemestre(cloture))
                                            .thenReturn(cloture));
                        }));
    }
}
