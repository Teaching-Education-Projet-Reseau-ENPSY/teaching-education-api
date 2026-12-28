package com.yowyob.teachingeducation.institutions.application.service;

import com.yowyob.teachingeducation.institutions.application.port.in.ConsultationInstitution;
import com.yowyob.teachingeducation.institutions.application.port.in.InscrireInstitutionUseCase;
import com.yowyob.teachingeducation.institutions.application.port.out.EvenementInstitutionCharge;
import com.yowyob.teachingeducation.institutions.application.port.out.InstitutionRepositoryPort;
import com.yowyob.teachingeducation.institutions.application.port.out.PiecesInstitutionPort;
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
import com.yowyob.teachingeducation.shared.securite.UtilisateurCourant;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Inscription d'une institution (CU03), complétion du dossier et consultation autorisée.
 */
@Service
public class InscriptionInstitutionService implements InscrireInstitutionUseCase {

    private final ContexteRequete contexte;
    private final InstitutionRepositoryPort depot;
    private final GererAutorisationsUseCase autorisations;
    private final PiecesInstitutionPort pieces;
    private final PublicationEvenements evenements;

    public InscriptionInstitutionService(
            ContexteRequete contexte,
            InstitutionRepositoryPort depot,
            GererAutorisationsUseCase autorisations,
            PiecesInstitutionPort pieces,
            PublicationEvenements evenements) {
        this.contexte = contexte;
        this.depot = depot;
        this.autorisations = autorisations;
        this.pieces = pieces;
        this.evenements = evenements;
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
                    .then(Mono.defer(() -> validerPieces(brouillon)))
                    .flatMap(valide -> depot.creer(valide))
                    .flatMap(enregistree -> autorisations
                            .attribuer(enregistree.id(), moi.id(), RoleCampus.ADMINISTRATEUR)
                            .then(Mono.defer(() -> depot.enregistrerTransition(TransitionInstitution.de(
                                    enregistree.id(),
                                    null,
                                    enregistree.etat(),
                                    enregistree.dossierComplet() ? "INSCRIPTION_SOUMISE" : "DOSSIER_INCOMPLET_ENREGISTRE",
                                    null,
                                    moi.id()))))
                            .thenReturn(enregistree))
                    .flatMap(enregistree -> enregistree.dossierComplet()
                            ? publierSoumission(enregistree).thenReturn(enregistree)
                            : Mono.just(enregistree));
        }).onErrorMap(RegleInstitutionException.class, e -> new Erreurs.RegleMetier(e.code(), e.getMessage()));
    }

    @Override
    @Transactional
    public Mono<Institution> completerDossier(CompleterDossierCommande commande) {
        return contexte.utilisateur().flatMap(moi -> verifierAdminInstitution(moi, commande.institutionId())
                .then(Mono.defer(() -> depot.trouver(commande.institutionId()))
                        .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Institution introuvable."))))
                .flatMap(actuelle -> {
                    Institution miseAJour = actuelle.completerDossier(
                            commande.pieceIdentiteRepresentantRef(),
                            commande.piecesReferences(),
                            commande.soumettre());
                    boolean resoumission = actuelle.etat() == EtatInstitution.REFUSEE;
                    boolean soumission = miseAJour.dossierComplet()
                            && (!actuelle.dossierComplet() || resoumission);
                    return validerPieces(miseAJour)
                            .flatMap(institutionMiseAJour -> depot.mettreAJourSiEtat(
                                    institutionMiseAJour, actuelle.etat(), actuelle.modifieeLe()))
                            .flatMap(sauvee -> {
                                if (!soumission) {
                                    return Mono.just(sauvee);
                                }
                                String action = resoumission ? "DOSSIER_RESOUMIS" : "DOSSIER_COMPLETE_SOUMIS";
                                return depot.enregistrerTransition(TransitionInstitution.de(
                                                sauvee.id(),
                                                actuelle.etat(),
                                                sauvee.etat(),
                                                action,
                                                null,
                                                moi.id()))
                                        .then(Mono.defer(() -> publierSoumission(sauvee)))
                                        .thenReturn(sauvee);
                            });
                }))
                .onErrorMap(RegleInstitutionException.class, e -> new Erreurs.RegleMetier(e.code(), e.getMessage()));
    }

    @Override
    public Mono<ConsultationInstitution> consulter(UUID institutionId) {
        return contexte.utilisateur().flatMap(moi -> autorisations.rolesPlateformeDe(moi.id())
                        .flatMap(rolesPlateforme -> rolesPlateforme.contains(RolePlateforme.ADMINISTRATEUR)
                                ? trouver(institutionId).map(ConsultationInstitution.Dossier::new)
                                : autorisations.rolesDans(moi.id(), institutionId)
                                        .flatMap(rolesCampus -> {
                                            if (rolesCampus.isEmpty()) {
                                                return Mono.error(new Erreurs.AccesRefuse());
                                            }
                                            return trouver(institutionId).map(institution ->
                                                    rolesCampus.contains(RoleCampus.ADMINISTRATEUR)
                                                            ? new ConsultationInstitution.Dossier(institution)
                                                            : new ConsultationInstitution.Resume(
                                                                    institution.nom(),
                                                                    institution.code(),
                                                                    institution.badgeVerifie(),
                                                                    institution.organisationKernelId()));
                                        })));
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

    private Mono<Institution> trouver(UUID institutionId) {
        return depot.trouver(institutionId)
                .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Institution introuvable.")));
    }

    private Mono<Institution> validerPieces(Institution institution) {
        Mono<Optional<String>> identite = institution.pieceIdentiteRepresentantRef() == null
                ? Mono.just(Optional.empty())
                : validerPiece(institution.pieceIdentiteRepresentantRef(), institution.id()).map(Optional::of);
        Mono<List<String>> autres = Flux.fromIterable(institution.piecesReferences())
                .concatMap(reference -> validerPiece(reference, institution.id()))
                .collectList();
        return Mono.zip(identite, autres)
                .map(resultat -> institution.avecPiecesValidees(resultat.getT1().orElse(null), resultat.getT2()));
    }

    private Mono<String> validerPiece(String reference, UUID institutionId) {
        return pieces.verifierEtRattacher(reference, institutionId)
                .switchIfEmpty(Mono.error(() ->
                        new Erreurs.RessourceIntrouvable("Pièce justificative introuvable.")));
    }

    private Mono<Void> publierSoumission(Institution institution) {
        EvenementInstitutionCharge charge = new EvenementInstitutionCharge(
                institution.id(), null, institution.soumisLe());
        return evenements.publier(EvenementAPublier.de(
                        "institutions.institution.soumise",
                        "institution-soumise:" + institution.id() + ":" + institution.soumisLe(),
                        institution.id(),
                        charge))
                .then();
    }

    private Mono<Void> verifierAdminInstitution(UtilisateurCourant moi, UUID institutionId) {
        return autorisations.rolesDans(moi.id(), institutionId)
                .flatMap(roles -> roles.contains(RoleCampus.ADMINISTRATEUR)
                        ? Mono.empty()
                        : Mono.error(new Erreurs.AccesRefuse("Seul un administrateur de l'institution peut modifier ce dossier.")));
    }

}
