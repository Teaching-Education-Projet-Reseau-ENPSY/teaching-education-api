package com.yowyob.teachingeducation.institutions.application.service;

import com.yowyob.teachingeducation.institutions.application.port.in.InscrireInstitutionUseCase;
import com.yowyob.teachingeducation.institutions.application.port.out.InstitutionRepositoryPort;
import com.yowyob.teachingeducation.institutions.application.port.out.KycKernelPort;
import com.yowyob.teachingeducation.institutions.application.port.out.OrganisationKernelPort;
import com.yowyob.teachingeducation.institutions.domain.EtatInstitution;
import com.yowyob.teachingeducation.institutions.domain.Institution;
import com.yowyob.teachingeducation.institutions.domain.RegleInstitutionException;
import com.yowyob.teachingeducation.institutions.domain.TransitionInstitution;
import com.yowyob.teachingeducation.kernel.KernelAppel;
import com.yowyob.teachingeducation.shared.autorisation.application.port.in.GererAutorisationsUseCase;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.autorisation.domain.RolePlateforme;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import com.yowyob.teachingeducation.shared.securite.UtilisateurCourant;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import java.util.Locale;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Mono;

/**
 * Inscription d'une institution (CU03), complétion du dossier et consultation autorisée.
 */
@Service
public class InscriptionInstitutionService implements InscrireInstitutionUseCase {

    private final ContexteRequete contexte;
    private final InstitutionRepositoryPort depot;
    private final GererAutorisationsUseCase autorisations;
    private final OrganisationKernelPort organisationsKernel;
    private final KycKernelPort kycKernel;

    public InscriptionInstitutionService(
            ContexteRequete contexte,
            InstitutionRepositoryPort depot,
            GererAutorisationsUseCase autorisations,
            OrganisationKernelPort organisationsKernel,
            KycKernelPort kycKernel) {
        this.contexte = contexte;
        this.depot = depot;
        this.autorisations = autorisations;
        this.organisationsKernel = organisationsKernel;
        this.kycKernel = kycKernel;
    }

    @Override
    @Transactional
    public Mono<Institution> inscrire(InscrireInstitutionCommande commande) {
        return contexte.utilisateur().flatMap(moi -> {
            Institution brouillon = Institution.inscrire(
                    commande.nom(),
                    commande.pays(),
                    commande.code(),
                    commande.type(),
                    commande.representantLegal(),
                    commande.emailInstitutionnel(),
                    commande.pieceIdentiteRepresentantRef(),
                    commande.piecesReferences(),
                    commande.soumettre(),
                    moi.id());

            return verifierUnicite(brouillon.emailInstitutionnel(), brouillon.code())
                    .then(depot.creer(brouillon))
                    .flatMap(enregistree -> autorisations
                            .attribuer(enregistree.id(), moi.id(), RoleCampus.ADMINISTRATEUR)
                            .then(depot.enregistrerTransition(TransitionInstitution.de(
                                    enregistree.id(),
                                    null,
                                    enregistree.etat(),
                                    enregistree.dossierComplet() ? "INSCRIPTION_SOUMISE" : "DOSSIER_INCOMPLET_ENREGISTRE",
                                    null,
                                    moi.id())))
                            .thenReturn(enregistree))
                    .flatMap(enregistree -> enregistree.dossierComplet()
                            ? synchroniserKernelEtKyc(enregistree, moi)
                            : Mono.just(enregistree));
        }).onErrorMap(RegleInstitutionException.class, e -> new Erreurs.RegleMetier(e.code(), e.getMessage()));
    }

    @Override
    @Transactional
    public Mono<Institution> completerDossier(CompleterDossierCommande commande) {
        return contexte.utilisateur().flatMap(moi -> verifierAdminInstitution(moi, commande.institutionId())
                .then(depot.trouver(commande.institutionId())
                        .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Institution introuvable."))))
                .flatMap(actuelle -> {
                    boolean etaitComplet = actuelle.dossierComplet();
                    Institution miseAJour = actuelle.completerDossier(
                            commande.pieceIdentiteRepresentantRef(),
                            commande.piecesReferences(),
                            commande.soumettre());
                    return depot.mettreAJour(miseAJour)
                            .flatMap(sauvee -> (!etaitComplet && sauvee.dossierComplet())
                                    ? depot.enregistrerTransition(TransitionInstitution.de(
                                            sauvee.id(),
                                            EtatInstitution.EN_ATTENTE,
                                            EtatInstitution.EN_ATTENTE,
                                            "DOSSIER_COMPLETE_SOUMIS",
                                            null,
                                            moi.id()))
                                            .then(synchroniserKernelEtKyc(sauvee, moi))
                                    : Mono.just(sauvee));
                }))
                .onErrorMap(RegleInstitutionException.class, e -> new Erreurs.RegleMetier(e.code(), e.getMessage()));
    }

    @Override
    public Mono<Institution> consulter(UUID institutionId) {
        return contexte.utilisateur().flatMap(moi -> verifierDroitLecture(moi, institutionId)
                .then(depot.trouver(institutionId)
                        .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Institution introuvable.")))));
    }

    private Mono<Void> verifierUnicite(String emailNormalise, String codeNormalise) {
        return depot.existeParEmail(emailNormalise.toLowerCase(Locale.ROOT))
                .flatMap(existeEmail -> existeEmail
                        ? Mono.error(new Erreurs.Conflit(
                                "EMAIL_INSTITUTIONNEL_DEJA_UTILISE",
                                "Cet e-mail institutionnel est déjà rattaché à une institution."))
                        : depot.existeParCode(codeNormalise.toUpperCase(Locale.ROOT)))
                .flatMap(existeCode -> existeCode
                        ? Mono.error(new Erreurs.Conflit(
                                "CODE_INSTITUTION_DEJA_UTILISE",
                                "Ce code d'institution est déjà utilisé."))
                        : Mono.empty());
    }

    private Mono<Institution> synchroniserKernelEtKyc(Institution institution, UtilisateurCourant moi) {
        KernelAppel appel = KernelAppel.utilisateur(moi.jeton(), moi.organisationKernel());
        Mono<Institution> apresKyc = (institution.pieceIdentiteRepresentantRef() != null && !institution.kycVerifie())
                ? kycKernel.verifierIdentite(institution.representantLegal(), institution.pieceIdentiteRepresentantRef(), appel)
                        .map(verifie -> verifie ? institution.marquerKycVerifie() : institution)
                : Mono.just(institution);

        return apresKyc.flatMap(inst -> inst.organisationKernelId() == null
                ? organisationsKernel.creerOrganisation(inst, appel)
                        .map(inst::avecOrganisationKernel)
                        .defaultIfEmpty(inst)
                : Mono.just(inst))
                .flatMap(finale -> finale.equals(institution) ? Mono.just(finale) : depot.mettreAJour(finale));
    }

    private Mono<Void> verifierAdminInstitution(UtilisateurCourant moi, UUID institutionId) {
        return autorisations.rolesDans(moi.id(), institutionId)
                .flatMap(roles -> roles.contains(RoleCampus.ADMINISTRATEUR)
                        ? Mono.empty()
                        : Mono.error(new Erreurs.AccesRefuse("Seul un administrateur de l'institution peut modifier ce dossier.")));
    }

    private Mono<Void> verifierDroitLecture(UtilisateurCourant moi, UUID institutionId) {
        return autorisations.rolesPlateformeDe(moi.id())
                .flatMap(rolesPlat -> {
                    if (rolesPlat.contains(RolePlateforme.ADMINISTRATEUR)) {
                        return Mono.empty();
                    }
                    return autorisations.rolesDans(moi.id(), institutionId)
                            .flatMap(rolesCampus -> rolesCampus.isEmpty()
                                    ? Mono.error(new Erreurs.AccesRefuse())
                                    : Mono.empty());
                });
    }
}
