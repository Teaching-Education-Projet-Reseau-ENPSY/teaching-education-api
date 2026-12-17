package com.yowyob.teachingeducation.institutions.application.service;

import com.yowyob.teachingeducation.institutions.application.port.in.GererVerificationInstitutionUseCase;
import com.yowyob.teachingeducation.institutions.application.port.out.EvenementInstitutionCharge;
import com.yowyob.teachingeducation.institutions.application.port.out.InstitutionRepositoryPort;
import com.yowyob.teachingeducation.institutions.domain.DecisionVerification;
import com.yowyob.teachingeducation.institutions.domain.EtatInstitution;
import com.yowyob.teachingeducation.institutions.domain.Institution;
import com.yowyob.teachingeducation.institutions.domain.RegleInstitutionException;
import com.yowyob.teachingeducation.institutions.domain.TransitionInstitution;
import com.yowyob.teachingeducation.shared.autorisation.application.port.in.GererAutorisationsUseCase;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.autorisation.domain.RolePlateforme;
import com.yowyob.teachingeducation.shared.evenement.EvenementAPublier;
import com.yowyob.teachingeducation.shared.evenement.PublicationEvenements;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import java.time.Instant;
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
    private final PublicationEvenements evenements;

    public VerificationInstitutionService(
            ContexteRequete contexte,
            InstitutionRepositoryPort depot,
            GererAutorisationsUseCase autorisations,
            PublicationEvenements evenements) {
        this.contexte = contexte;
        this.depot = depot;
        this.autorisations = autorisations;
        this.evenements = evenements;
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

                    return depot.mettreAJourSiEtat(suivante, actuelle.etat(), actuelle.modifieeLe())
                            .flatMap(sauvee -> enregistrerEtPublier(
                                    sauvee,
                                    actuelle.etat(),
                                    action,
                                    sauvee.motifDecision(),
                                    admin.id(),
                                    decision == DecisionVerification.ACCEPTER
                                            ? "institutions.institution.verifiee"
                                            : "institutions.institution.refusee",
                                    decision == DecisionVerification.ACCEPTER
                                            ? "institution-verifiee:" + sauvee.id()
                                            : "institution-refusee:" + sauvee.id() + ":" + sauvee.modifieeLe(),
                                    sauvee.modifieeLe()));
                }))
                .onErrorMap(RegleInstitutionException.class, e -> new Erreurs.RegleMetier(e.code(), e.getMessage()));
    }

    @Override
    @Transactional
    public Mono<Institution> suspendre(UUID institutionId, String motif) {
        return contexte.administrateurPlateforme()
                .flatMap(admin -> trouverOu404(institutionId).flatMap(actuelle -> {
                    Institution suspendue = actuelle.suspendre(admin.id(), motif);
                    return depot.mettreAJourSiEtat(suspendue, actuelle.etat(), actuelle.modifieeLe())
                            .flatMap(sauvee -> enregistrerEtPublier(
                                    sauvee, actuelle.etat(), "SUSPENSION", sauvee.motifDecision(), admin.id(),
                                    "institutions.institution.suspendue",
                                    "institution-suspendue:" + sauvee.id() + ":" + sauvee.modifieeLe(),
                                    sauvee.modifieeLe()));
                }))
                .onErrorMap(RegleInstitutionException.class, e -> new Erreurs.RegleMetier(e.code(), e.getMessage()));
    }

    @Override
    @Transactional
    public Mono<Institution> retablir(UUID institutionId) {
        return contexte.administrateurPlateforme()
                .flatMap(admin -> trouverOu404(institutionId).flatMap(actuelle -> {
                    Institution retablie = actuelle.retablir(admin.id());
                    return depot.mettreAJourSiEtat(retablie, actuelle.etat(), actuelle.modifieeLe())
                            .flatMap(sauvee -> enregistrerEtPublier(
                                    sauvee, actuelle.etat(), "RETABLISSEMENT", null, admin.id(),
                                    "institutions.institution.retablie",
                                    "institution-retablie:" + sauvee.id() + ":" + sauvee.modifieeLe(),
                                    sauvee.modifieeLe()));
                }))
                .onErrorMap(RegleInstitutionException.class, e -> new Erreurs.RegleMetier(e.code(), e.getMessage()));
    }

    @Override
    @Transactional
    public Mono<Institution> demanderRevocation(UUID institutionId, String motif) {
        return contexte.administrateurPlateforme()
                .flatMap(admin -> trouverOu404(institutionId).flatMap(actuelle -> {
                    Institution avecDemande = actuelle.demanderRevocation(admin.id(), motif);
                    return depot.mettreAJourSiEtat(avecDemande, actuelle.etat(), actuelle.modifieeLe())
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

                    return depot.mettreAJourSiEtat(resultat, actuelle.etat(), actuelle.modifieeLe())
                            .flatMap(sauvee -> {
                                if (confirme) {
                                    return enregistrerEtPublier(
                                            sauvee, actuelle.etat(), action, motifJournal, secondAdmin.id(),
                                            "institutions.institution.revoquee",
                                            "institution-revoquee:" + sauvee.id(),
                                            sauvee.modifieeLe());
                                }
                                return depot.enregistrerTransition(TransitionInstitution.de(
                                                sauvee.id(), actuelle.etat(), sauvee.etat(), action, motifJournal,
                                                secondAdmin.id()))
                                        .thenReturn(sauvee);
                            });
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
                            .flatMap(rolesCampus -> !rolesCampus.contains(RoleCampus.ADMINISTRATEUR)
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

    private Mono<Institution> enregistrerEtPublier(
            Institution institution,
            EtatInstitution precedent,
            String action,
            String motif,
            String auteurId,
            String typeEvenement,
            String cleIdempotence,
            Instant depuis) {
        return depot.enregistrerTransition(TransitionInstitution.de(
                        institution.id(), precedent, institution.etat(), action, motif, auteurId))
                .then(Mono.defer(() -> evenements.publier(EvenementAPublier.de(
                        typeEvenement,
                        cleIdempotence,
                        institution.id(),
                        new EvenementInstitutionCharge(institution.id(), motif, depuis)))))
                .thenReturn(institution);
    }
}
