package com.yowyob.teachingeducation.campus.application.service;

import com.yowyob.teachingeducation.campus.application.port.in.GererInscriptionsUseCase;
import com.yowyob.teachingeducation.campus.application.port.out.ClasseVirtuelleRepositoryPort;
import com.yowyob.teachingeducation.campus.application.port.out.InscriptionRepositoryPort;
import com.yowyob.teachingeducation.campus.application.port.out.ProgrammeRepositoryPort;
import com.yowyob.teachingeducation.campus.domain.EtatInscription;
import com.yowyob.teachingeducation.campus.domain.EtatProgramme;
import com.yowyob.teachingeducation.campus.domain.Inscription;
import com.yowyob.teachingeducation.shared.autorisation.application.port.in.GererAutorisationsUseCase;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Mono;

@Service
public class InscriptionService implements GererInscriptionsUseCase {

    private final ContexteRequete contexte;
    private final InscriptionRepositoryPort inscriptions;
    private final ProgrammeRepositoryPort programmes;
    private final ClasseVirtuelleRepositoryPort classes;
    private final GererAutorisationsUseCase autorisations;
    private final TransactionalOperator transactions;

    public InscriptionService(
            ContexteRequete contexte,
            InscriptionRepositoryPort inscriptions,
            ProgrammeRepositoryPort programmes,
            ClasseVirtuelleRepositoryPort classes,
            GererAutorisationsUseCase autorisations,
            TransactionalOperator transactions) {
        this.contexte = contexte;
        this.inscriptions = inscriptions;
        this.programmes = programmes;
        this.classes = classes;
        this.autorisations = autorisations;
        this.transactions = transactions;
    }

    @Override
    public Mono<Inscription> inscrire(InscrireEtudiantCommande commande) {
        String etudiantIdNormalise = commande.etudiantId() == null ? "" : commande.etudiantId().trim();
        return contexte.institution(RoleCampus.ADMINISTRATEUR)
                .flatMap(ctx -> programmes.trouver(commande.programmeId(), ctx.institutionId())
                        .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Programme introuvable.")))
                        .flatMap(p -> {
                            if (p.etat() != EtatProgramme.PUBLIE) {
                                return Mono.error(new Erreurs.RegleMetier(
                                        "PROGRAMME_NON_PUBLIE",
                                        "Impossible d'inscrire un étudiant à un programme non publié."));
                            }
                            return verifierEtudiantInstitution(ctx.institutionId(), etudiantIdNormalise)
                                    .then(inscriptions.existeInscription(ctx.institutionId(), etudiantIdNormalise, p.id()))
                                    .flatMap(existe -> existe
                                            ? Mono.error(new Erreurs.Conflit("INSCRIPTION_EXISTANTE", "Cet étudiant est déjà inscrit à ce programme."))
                                            : inscriptions.enregistrer(Inscription.nouvelle(ctx.institutionId(), etudiantIdNormalise, p.id())));
                        }));
    }

    private Mono<Void> verifierEtudiantInstitution(UUID institutionId, String etudiantId) {
        if (etudiantId.isBlank()) {
            return Mono.error(new Erreurs.RequeteInvalide("ETUDIANT_INVALIDE", "L'identifiant de l'étudiant est obligatoire."));
        }
        return autorisations.rolesDans(etudiantId, institutionId)
                .flatMap(roles -> {
                    if (roles.isEmpty()) {
                        return Mono.error(new Erreurs.RegleMetier(
                                "ETUDIANT_HORS_INSTITUTION",
                                "Cet étudiant n'appartient pas à cette institution."));
                    }
                    if (!roles.contains(RoleCampus.ETUDIANT)) {
                        return Mono.error(new Erreurs.RegleMetier(
                                "ROLE_ETUDIANT_REQUIS",
                                "L'utilisateur ne détient pas le rôle ETUDIANT dans cette institution."));
                    }
                    return Mono.empty();
                });
    }

    @Override
    public Mono<PageReponse<Inscription>> listerParProgramme(UUID programmeId, PageDemandee page) {
        return contexte.institution(RoleCampus.ADMINISTRATEUR, RoleCampus.FORMATEUR)
                .flatMap(ctx -> programmes.trouver(programmeId, ctx.institutionId())
                        .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Programme introuvable.")))
                        .flatMap(p -> PageReponse.de(
                                inscriptions.pageParProgramme(ctx.institutionId(), p.id(), page),
                                inscriptions.compterParProgramme(ctx.institutionId(), p.id()),
                                page)));
    }

    @Override
    public Mono<Inscription> changerEtat(UUID inscriptionId, EtatInscription nouvelEtat) {
        return contexte.institution(RoleCampus.ADMINISTRATEUR)
                .flatMap(ctx -> inscriptions.trouver(inscriptionId, ctx.institutionId())
                        .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Inscription introuvable.")))
                        .flatMap(ins -> {
                            Inscription miseAJour = ins.changerEtat(nouvelEtat);
                            Mono<Inscription> action = inscriptions.mettreAJour(miseAJour);
                            if (nouvelEtat == EtatInscription.ANNULEE) {
                                // Seule l'annulation retire définitivement l'étudiant des classes du programme
                                return transactions.transactional(
                                        action.flatMap(saved -> classes
                                                .retirerMembreDesClassesDuProgramme(ctx.institutionId(), saved.programmeId(), saved.etudiantId())
                                                .thenReturn(saved)));
                            }
                            return action;
                        }));
    }
}