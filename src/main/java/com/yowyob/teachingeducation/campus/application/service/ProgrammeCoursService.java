package com.yowyob.teachingeducation.campus.application.service;

import com.yowyob.teachingeducation.campus.application.port.in.ConsulterCoursProgrammeUseCase;
import com.yowyob.teachingeducation.campus.application.port.out.ProgrammeCoursRepositoryPort;
import com.yowyob.teachingeducation.campus.application.port.out.ProgrammeRepositoryPort;
import com.yowyob.teachingeducation.campus.domain.EtatProgramme;
import com.yowyob.teachingeducation.campus.domain.ProgrammeCours;
import com.yowyob.teachingeducation.catalogue.application.port.in.ConsulterEtatCoursUseCase;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
public class ProgrammeCoursService implements ConsulterCoursProgrammeUseCase {

    private final ContexteRequete contexte;
    private final ProgrammeRepositoryPort programmes;
    private final ProgrammeCoursRepositoryPort liens;
    private final ConsulterEtatCoursUseCase etatsCours;

    public ProgrammeCoursService(
            ContexteRequete contexte,
            ProgrammeRepositoryPort programmes,
            ProgrammeCoursRepositoryPort liens,
            ConsulterEtatCoursUseCase etatsCours) {
        this.contexte = contexte;
        this.programmes = programmes;
        this.liens = liens;
        this.etatsCours = etatsCours;
    }

    public Mono<ProgrammeCours> ajouterCours(UUID programmeId, UUID coursId) {
        return contexte.institution(RoleCampus.ADMINISTRATEUR)
                .flatMap(ctx -> programmes.trouver(programmeId, ctx.institutionId())
                        .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Programme introuvable.")))
                        .flatMap(p -> {
                            if (p.etat() != EtatProgramme.BROUILLON) {
                                return Mono.error(new Erreurs.RegleMetier(
                                        "PROGRAMME_NON_MODIFIABLE",
                                        "Un programme publié ou archivé ne peut plus être modifié ; créez une nouvelle version."));
                            }
                            return verifierCoursCatalogue(coursId, ctx.institutionId())
                                    .then(Mono.defer(() -> liens.enregistrer(
                                            ProgrammeCours.nouveau(ctx.institutionId(), p.id(), coursId))));
                        }));
    }

    public Flux<ProgrammeCours> listerCours(UUID programmeId) {
        return contexte.institution(RoleCampus.ADMINISTRATEUR, RoleCampus.FORMATEUR)
                .flatMapMany(ctx -> programmes.trouver(programmeId, ctx.institutionId())
                        .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Programme introuvable.")))
                        .flatMapMany(p -> liens.listerParProgramme(p.id(), ctx.institutionId())));
    }

    public Mono<Void> retirerCours(UUID programmeId, UUID coursId) {
        return contexte.institution(RoleCampus.ADMINISTRATEUR)
                .flatMap(ctx -> programmes.trouver(programmeId, ctx.institutionId())
                        .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Programme introuvable.")))
                        .flatMap(p -> {
                            if (p.etat() != EtatProgramme.BROUILLON) {
                                return Mono.error(new Erreurs.RegleMetier(
                                        "PROGRAMME_NON_MODIFIABLE",
                                        "Un programme publié ou archivé ne peut plus être modifié ; créez une nouvelle version."));
                            }
                            return liens.supprimer(p.id(), coursId, ctx.institutionId());
                        }));
    }

    @Override
    public Mono<List<String>> coursDe(UUID institutionId, UUID programmeVersionId) {
        return liens.listerParProgramme(programmeVersionId, institutionId)
                .map(lien -> lien.coursId().toString())
                .collectList();
    }

    private Mono<Void> verifierCoursCatalogue(UUID coursId, UUID institutionId) {
        return etatsCours.etatDuCours(coursId)
                .switchIfEmpty(Mono.error(() -> new Erreurs.RegleMetier(
                        "COURS_NON_PUBLIE",
                        "Ce cours n'existe pas ou n'a jamais été publié dans le catalogue.")))
                .flatMap(etat -> {
                    if (!etat.publie()) {
                        return Mono.error(new Erreurs.RegleMetier(
                                "COURS_RETIRE",
                                "Ce cours est retiré du catalogue."));
                    }
                    if (!institutionId.equals(etat.institutionId())) {
                        return Mono.error(new Erreurs.RegleMetier(
                                "COURS_AUTRE_INSTITUTION",
                                "Ce cours n'appartient pas à cette institution."));
                    }
                    return Mono.empty();
                });
    }
}