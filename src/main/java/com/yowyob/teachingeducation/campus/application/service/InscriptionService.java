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
import com.yowyob.teachingeducation.shared.evenement.EvenementAPublier;
import com.yowyob.teachingeducation.shared.evenement.PublicationEvenements;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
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
    private final PublicationEvenements evenements;
    private final TransactionalOperator transactions;
    private final Clock horloge;

    @Autowired
    public InscriptionService(
            ContexteRequete contexte,
            InscriptionRepositoryPort inscriptions,
            ProgrammeRepositoryPort programmes,
            ClasseVirtuelleRepositoryPort classes,
            GererAutorisationsUseCase autorisations,
            PublicationEvenements evenements,
            TransactionalOperator transactions) {
        this(contexte, inscriptions, programmes, classes, autorisations, evenements, transactions, Clock.systemUTC());
    }

    InscriptionService(
            ContexteRequete contexte,
            InscriptionRepositoryPort inscriptions,
            ProgrammeRepositoryPort programmes,
            ClasseVirtuelleRepositoryPort classes,
            GererAutorisationsUseCase autorisations,
            PublicationEvenements evenements,
            TransactionalOperator transactions,
            Clock horloge) {
        this.contexte = contexte;
        this.inscriptions = inscriptions;
        this.programmes = programmes;
        this.classes = classes;
        this.autorisations = autorisations;
        this.evenements = evenements;
        this.transactions = transactions;
        this.horloge = horloge;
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
                                    .then(inscriptions.trouverParEtudiantEtProgramme(ctx.institutionId(), etudiantIdNormalise, p.id()))
                                    .flatMap(existante -> {
                                        if (existante.etat() != EtatInscription.ANNULEE) {
                                            return Mono.error(new Erreurs.Conflit(
                                                    "INSCRIPTION_EXISTANTE",
                                                    "Cet étudiant est déjà inscrit à ce programme."));
                                        }
                                        Inscription reactivee = existante.reinscrire();
                                        Instant depuis = Instant.now(horloge);
                                        return transactions.transactional(
                                                inscriptions.mettreAJour(reactivee)
                                                        .flatMap(saved -> evenements.publier(EvenementAPublier.de(
                                                                        "campus.inscription.reactivee",
                                                                        "inscription-reactivee:" + saved.id() + ":" + depuis,
                                                                        ctx.institutionId(),
                                                                        new InscriptionSuspendueOuReactiveeCharge(
                                                                                saved.id(),
                                                                                saved.institutionId(),
                                                                                saved.etudiantId(),
                                                                                depuis)))
                                                                .thenReturn(saved)));
                                    })
                                    .switchIfEmpty(Mono.defer(() -> {
                                        Inscription nouvelle = Inscription.nouvelle(ctx.institutionId(), etudiantIdNormalise, p.id());
                                        return transactions.transactional(
                                                inscriptions.enregistrer(nouvelle)
                                                        .flatMap(saved -> evenements.publier(EvenementAPublier.de(
                                                                        "campus.inscription.creee",
                                                                        "inscription-creee:" + saved.id(),
                                                                        ctx.institutionId(),
                                                                        new InscriptionCreeeCharge(
                                                                                saved.id(),
                                                                                saved.institutionId(),
                                                                                saved.etudiantId(),
                                                                                saved.programmeId())))
                                                                .thenReturn(saved)));
                                    }));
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
                            if (miseAJour.etat() == ins.etat()) {
                                return Mono.just(ins);
                            }
                            Instant depuis = Instant.now(horloge);
                            EvenementAPublier evenement = construireEvenementChangementEtat(ctx.institutionId(), miseAJour, depuis);
                            Mono<Inscription> action = inscriptions.mettreAJour(miseAJour);
                            if (nouvelEtat == EtatInscription.ANNULEE) {
                                action = action.flatMap(saved -> classes
                                        .retirerMembreDesClassesDuProgramme(ctx.institutionId(), saved.programmeId(), saved.etudiantId())
                                        .thenReturn(saved));
                            }
                            if (evenement != null) {
                                action = action.flatMap(saved -> evenements.publier(evenement).thenReturn(saved));
                            }
                            return transactions.transactional(action);
                        }));
    }

    private static EvenementAPublier construireEvenementChangementEtat(UUID institutionId, Inscription ins, Instant depuis) {
        return switch (ins.etat()) {
            case SUSPENDUE -> EvenementAPublier.de(
                    "campus.inscription.suspendue",
                    "inscription-suspendue:" + ins.id() + ":" + depuis,
                    institutionId,
                    new InscriptionSuspendueOuReactiveeCharge(ins.id(), ins.institutionId(), ins.etudiantId(), depuis));
            case ACTIVE -> EvenementAPublier.de(
                    "campus.inscription.reactivee",
                    "inscription-reactivee:" + ins.id() + ":" + depuis,
                    institutionId,
                    new InscriptionSuspendueOuReactiveeCharge(ins.id(), ins.institutionId(), ins.etudiantId(), depuis));
            case ANNULEE -> EvenementAPublier.de(
                    "campus.inscription.retiree",
                    "inscription-retiree:" + ins.id(),
                    institutionId,
                    new InscriptionRetireeCharge(ins.id(), ins.institutionId(), ins.etudiantId()));
        };
    }

    record InscriptionCreeeCharge(UUID inscriptionId, UUID institutionId, String etudiantId, UUID programmeVersionId) {
    }

    record InscriptionRetireeCharge(UUID inscriptionId, UUID institutionId, String etudiantId) {
    }

    record InscriptionSuspendueOuReactiveeCharge(UUID inscriptionId, UUID institutionId, String etudiantId, Instant depuis) {
    }
}