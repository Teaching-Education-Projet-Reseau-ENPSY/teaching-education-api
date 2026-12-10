package com.yowyob.teachingeducation.institutions.application.service;

import com.yowyob.teachingeducation.institutions.application.port.in.GererVerificationInstitutionUseCase;
import com.yowyob.teachingeducation.institutions.application.port.out.InstitutionRepositoryPort;
import com.yowyob.teachingeducation.institutions.application.port.out.OrganisationKernelPort;
import com.yowyob.teachingeducation.institutions.domain.DecisionVerification;
import com.yowyob.teachingeducation.institutions.domain.EtatInstitution;
import com.yowyob.teachingeducation.institutions.domain.Institution;
import com.yowyob.teachingeducation.institutions.domain.RegleInstitutionException;
import com.yowyob.teachingeducation.institutions.domain.TransitionInstitution;
import com.yowyob.teachingeducation.shared.autorisation.application.port.in.GererAutorisationsUseCase;
import com.yowyob.teachingeducation.shared.autorisation.domain.RolePlateforme;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * File de vérification de l'administrateur de la plateforme et transitions d'état d'une
 * institution (CU04, CU05).
 */
@Service
public class VerificationInstitutionService implements GererVerificationInstitutionUseCase {

    private final ContexteRequete contexte;
    private final InstitutionRepositoryPort depot;
    private final GererAutorisationsUseCase autorisations;
    private final OrganisationKernelPort organisationsKernel;

    public VerificationInstitutionService(
            ContexteRequete contexte,
            InstitutionRepositoryPort depot,
            GererAutorisationsUseCase autorisations,
            OrganisationKernelPort organisationsKernel) {
        this.contexte = contexte;
        this.depot = depot;
        this.autorisations = autorisations;
        this.organisationsKernel = organisationsKernel;
    }

    @Override
    public Mono<PageReponse<Institution>> fileVerification(PageDemandee page) {
        return contexte.administrateurPlateforme()
                .flatMap(admin -> PageReponse.de(depot.fileEnAttente(page), depot.compterFileEnAttente(), page));
    }

    @Override
    public Mono<PageReponse<Institution>> lister(EtatInstitution etat, PageDemandee page) {
        return contexte.administrateurPlateforme()
                .flatMap(admin -> PageReponse.de(depot.pageParEtat(etat, page), depot.compterParEtat(etat), page));
    }

    @Override
    @Transactional
    public Mono<Institution> verifier(UUID institutionId, DecisionVerification decision, String motif) {
        if (decision == null) {
            return Mono.error(new Erreurs.RequeteInvalide("DECISION_OBLIGATOIRE", "Précisez la décision : ACCEPTER ou REFUSER."));
        }
        return contexte.administrateurPlateforme()
                .flatMap(admin -> trouverOu404(institutionId).flatMap(actuelle -> {
                    Institution suivante = decision == DecisionVerification.ACCEPTER
                            ? actuelle.accepter(admin.id())
                            : actuelle.refuser(admin.id(), motif);
                    String action = decision == DecisionVerification.ACCEPTER
                            ? "VERIFICATION_ACCEPTEE"
                            : "VERIFICATION_REFUSEE";
                    Mono<Void> synchroKernel = decision == DecisionVerification.ACCEPTER
                            ? organisationsKernel.approuver(suivante.organisationKernelId())
                            : organisationsKernel.refuser(suivante.organisationKernelId(), suivante.motifDecision());

                    return depot.mettreAJour(suivante)
                            .flatMap(sauvee -> depot.enregistrerTransition(TransitionInstitution.de(
                                    sauvee.id(),
                                    actuelle.etat(),
                                    sauvee.etat(),
                                    action,
                                    sauvee.motifDecision(),
                                    admin.id())).thenReturn(sauvee))
                            .flatMap(sauvee -> synchroKernel.thenReturn(sauvee));
                }))
                .onErrorMap(RegleInstitutionException.class, e -> new Erreurs.RegleMetier(e.code(), e.getMessage()));
    }

    @Override
    @Transactional
    public Mono<Institution> suspendre(UUID institutionId, String motif) {
        return contexte.administrateurPlateforme()
                .flatMap(admin -> trouverOu404(institutionId).flatMap(actuelle -> {
                    Institution suspendue = actuelle.suspendre(admin.id(), motif);
                    return depot.mettreAJour(suspendue)
                            .flatMap(sauvee -> depot.enregistrerTransition(TransitionInstitution.de(
                                    sauvee.id(),
                                    actuelle.etat(),
                                    sauvee.etat(),
                                    "SUSPENSION",
                                    sauvee.motifDecision(),
                                    admin.id())).thenReturn(sauvee))
                            .flatMap(sauvee -> organisationsKernel
                                    .suspendre(sauvee.organisationKernelId(), sauvee.motifDecision())
                                    .thenReturn(sauvee));
                }))
                .onErrorMap(RegleInstitutionException.class, e -> new Erreurs.RegleMetier(e.code(), e.getMessage()));
    }

    @Override
    @Transactional
    public Mono<Institution> retablir(UUID institutionId) {
        return contexte.administrateurPlateforme()
                .flatMap(admin -> trouverOu404(institutionId).flatMap(actuelle -> {
                    Institution retablie = actuelle.retablir(admin.id());
                    return depot.mettreAJour(retablie)
                            .flatMap(sauvee -> depot.enregistrerTransition(TransitionInstitution.de(
                                    sauvee.id(),
                                    actuelle.etat(),
                                    sauvee.etat(),
                                    "RETABLISSEMENT",
                                    null,
                                    admin.id())).thenReturn(sauvee))
                            .flatMap(sauvee -> organisationsKernel
                                    .retablir(sauvee.organisationKernelId())
                                    .thenReturn(sauvee));
                }))
                .onErrorMap(RegleInstitutionException.class, e -> new Erreurs.RegleMetier(e.code(), e.getMessage()));
    }

    @Override
    @Transactional
    public Mono<Institution> demanderRevocation(UUID institutionId, String motif) {
        return contexte.administrateurPlateforme()
                .flatMap(admin -> trouverOu404(institutionId).flatMap(actuelle -> {
                    Institution avecDemande = actuelle.demanderRevocation(admin.id(), motif);
                    return depot.mettreAJour(avecDemande)
                            .flatMap(sauvee -> depot.enregistrerTransition(TransitionInstitution.de(
                                    sauvee.id(),
                                    actuelle.etat(),
                                    sauvee.etat(),
                                    "DEMANDE_REVOCATION",
                                    sauvee.revocationMotif(),
                                    admin.id())).thenReturn(sauvee));
                }))
                .onErrorMap(RegleInstitutionException.class, e -> new Erreurs.RegleMetier(e.code(), e.getMessage()));
    }

    @Override
    @Transactional
    public Mono<Institution> confirmerRevocation(UUID institutionId, boolean confirme) {
        return contexte.administrateurPlateforme()
                .flatMap(secondAdmin -> trouverOu404(institutionId).flatMap(actuelle -> {
                    Institution resultat = actuelle.confirmerRevocation(secondAdmin.id(), confirme);
                    String action = confirme ? "REVOCATION_CONFIRMEE" : "REVOCATION_REFUSEE_PAR_SECOND_ADMIN";
                    String motifJournal = confirme ? resultat.motifDecision() : actuelle.revocationMotif();
                    Mono<Void> synchroKernel = confirme
                            ? organisationsKernel.fermer(resultat.organisationKernelId(), resultat.motifDecision())
                            : Mono.empty();

                    return depot.mettreAJour(resultat)
                            .flatMap(sauvee -> depot.enregistrerTransition(TransitionInstitution.de(
                                    sauvee.id(),
                                    actuelle.etat(),
                                    sauvee.etat(),
                                    action,
                                    motifJournal,
                                    secondAdmin.id())).thenReturn(sauvee))
                            .flatMap(sauvee -> synchroKernel.thenReturn(sauvee));
                }))
                .onErrorMap(RegleInstitutionException.class, e -> new Erreurs.RegleMetier(e.code(), e.getMessage()));
    }

    @Override
    public Flux<TransitionInstitution> historique(UUID institutionId) {
        return contexte.utilisateur().flatMapMany(moi -> autorisations.rolesPlateformeDe(moi.id())
                .flatMap(rolesPlat -> {
                    if (rolesPlat.contains(RolePlateforme.ADMINISTRATEUR)) {
                        return Mono.empty();
                    }
                    return autorisations.rolesDans(moi.id(), institutionId)
                            .flatMap(rolesCampus -> rolesCampus.isEmpty()
                                    ? Mono.error(new Erreurs.AccesRefuse())
                                    : Mono.empty());
                })
                .then(trouverOu404(institutionId))
                .flatMapMany(inst -> depot.historique(inst.id())));
    }

    private Mono<Institution> trouverOu404(UUID institutionId) {
        return depot.trouver(institutionId)
                .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Institution introuvable.")));
    }
}
