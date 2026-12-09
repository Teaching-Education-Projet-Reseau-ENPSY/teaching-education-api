package com.yowyob.teachingeducation.evaluation.application.service;

import com.yowyob.teachingeducation.evaluation.application.port.in.GererReferentielAcademiqueUseCase;
import com.yowyob.teachingeducation.evaluation.application.port.out.StructureAcademiquePort;
import com.yowyob.teachingeducation.evaluation.domain.StructureSemestre;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Mono;

@Service
public class ReferentielAcademiqueService implements GererReferentielAcademiqueUseCase {

    private final ContexteRequete contexte;
    private final StructureAcademiquePort structurePort;

    public ReferentielAcademiqueService(ContexteRequete contexte, StructureAcademiquePort structurePort) {
        this.contexte = contexte;
        this.structurePort = structurePort;
    }

    @Override
    @Transactional
    public Mono<StructureSemestre> synchroniserSemestre(SynchroniserSemestreCommande commande) {
        return contexte.institution(RoleCampus.FORMATEUR, RoleCampus.ADMINISTRATEUR)
                .flatMap(ctx -> {
                    List<StructureSemestre.UniteEnseignement> ues = commande.ues().stream()
                            .map(u -> new StructureSemestre.UniteEnseignement(
                                    u.ueId(),
                                    u.code(),
                                    u.libelle(),
                                    u.credits(),
                                    u.matieres().stream()
                                            .map(m -> new StructureSemestre.MatiereAcademique(
                                                    m.matiereId(), m.code(), m.libelle(), m.coefficient()))
                                            .toList()))
                            .toList();
                    Instant clotureLe = commande.cloture() ? Instant.now() : null;
                    StructureSemestre structure = new StructureSemestre(
                            ctx.institutionId(),
                            commande.programmeVersionId(),
                            commande.semestreId(),
                            commande.libelle(),
                            commande.cloture(),
                            clotureLe,
                            ues);
                    return structurePort.enregistrer(structure);
                });
    }

    @Override
    @Transactional
    public Mono<StructureSemestre> cloturerSemestre(UUID semestreId) {
        return contexte.institution(RoleCampus.FORMATEUR, RoleCampus.ADMINISTRATEUR)
                .flatMap(ctx -> structurePort.trouverSemestreParId(semestreId, ctx.institutionId())
                        .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Semestre introuvable.")))
                        .flatMap(s -> {
                            if (s.cloture()) {
                                return Mono.just(s);
                            }
                            StructureSemestre cloture = new StructureSemestre(
                                    s.institutionId(), s.programmeVersionId(), s.semestreId(),
                                    s.libelle(), true, Instant.now(), s.ues());
                            return structurePort.enregistrer(cloture);
                        }));
    }
}
