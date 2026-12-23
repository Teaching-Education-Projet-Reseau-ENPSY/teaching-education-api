package com.yowyob.teachingeducation.comptes.application.service;

import com.yowyob.teachingeducation.comptes.application.port.in.GererDonneesPersonnellesUseCase;
import com.yowyob.teachingeducation.comptes.application.port.in.TraiterSuppressionsUseCase;
import com.yowyob.teachingeducation.comptes.application.port.out.ConsentementRepositoryPort;
import com.yowyob.teachingeducation.comptes.application.port.out.SuppressionRepositoryPort;
import com.yowyob.teachingeducation.comptes.application.port.out.VersementsEnCoursPort;
import com.yowyob.teachingeducation.comptes.domain.Consentement;
import com.yowyob.teachingeducation.comptes.domain.DocumentConsentement;
import com.yowyob.teachingeducation.comptes.domain.Horodatage;
import com.yowyob.teachingeducation.comptes.domain.PolitiqueConfidentialite;
import com.yowyob.teachingeducation.comptes.domain.SuppressionCompte;
import com.yowyob.teachingeducation.shared.autorisation.application.port.in.GererAutorisationsUseCase;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import com.yowyob.teachingeducation.shared.securite.UtilisateurCourant;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import java.util.Optional;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

/**
 * Chaque cas commence par {@link #comptePublic()} : l'utilisateur connecté (401 sinon), qui ne doit
 * être membre d'aucune institution (403 COMPTE_CAMPUS sinon : ses données relèvent de son campus).
 */
@Service
public class DonneesPersonnellesService implements GererDonneesPersonnellesUseCase {

    private static final DocumentConsentement POLITIQUE = DocumentConsentement.POLITIQUE_CONFIDENTIALITE;

    private final ContexteRequete contexte;
    private final GererAutorisationsUseCase autorisations;
    private final ConsentementRepositoryPort consentements;
    private final PolitiqueConfidentialite politique;
    private final SuppressionRepositoryPort suppressions;
    private final VersementsEnCoursPort versements;
    private final TraiterSuppressionsUseCase traitements;

    public DonneesPersonnellesService(ContexteRequete contexte, GererAutorisationsUseCase autorisations,
            ConsentementRepositoryPort consentements, PolitiqueConfidentialite politique,
            SuppressionRepositoryPort suppressions, VersementsEnCoursPort versements,
            TraiterSuppressionsUseCase traitements) {
        this.contexte = contexte;
        this.autorisations = autorisations;
        this.consentements = consentements;
        this.politique = politique;
        this.suppressions = suppressions;
        this.versements = versements;
        this.traitements = traitements;
    }

    @Override
    public Mono<MonCompte> consulter() {
        return comptePublic().flatMap(moi -> Mono.zip(
                        consentements.trouver(moi.id(), POLITIQUE, politique.version()).hasElement(),
                        consentements.dernier(moi.id(), POLITIQUE).map(Optional::of)
                                .defaultIfEmpty(Optional.empty()),
                        suppressions.trouver(moi.id()).map(Optional::of)
                                .defaultIfEmpty(Optional.empty()))
                .map(t -> new MonCompte(moi.id(), moi.email(), moi.nomUtilisateur(), politique,
                        t.getT2().orElse(null), !t.getT1(), t.getT3().orElse(null))));
    }

    @Override
    public Mono<ConsentementEnregistre> consentir(ConsentirCommande commande) {
        return comptePublic().flatMap(moi -> {
            if (commande.document() != POLITIQUE || !politique.version().equals(commande.version())) {
                return Mono.error(new Erreurs.Conflit("POLITIQUE_PERIMEE",
                        "Cette version de la politique n'est plus en vigueur : relisez la version actuelle."));
            }
            return existant(moi).switchIfEmpty(Mono.defer(() -> {
                Consentement nouveau = Consentement.nouveau(moi.id(), POLITIQUE, politique.version());
                // Faux : une requête simultanée l'a enregistré entre la lecture et l'insertion.
                return consentements.inserer(nouveau).flatMap(cree -> cree
                        ? Mono.just(new ConsentementEnregistre(nouveau, true))
                        : existant(moi));
            }));
        });
    }

    @Override
    public Mono<PageReponse<Consentement>> consentements(PageDemandee page) {
        return comptePublic().flatMap(moi ->
                PageReponse.de(consentements.page(moi.id(), page), consentements.compter(moi.id()), page));
    }

    @Override
    public Mono<SuppressionCompte> supprimer(SupprimerCommande commande) {
        return comptePublic().flatMap(moi -> {
            if (commande == null || !SuppressionCompte.CONFIRMATION.equals(commande.confirmation())) {
                return Mono.error(new Erreurs.RequeteInvalide("CONFIRMATION_INVALIDE",
                        "Pour supprimer votre compte, confirmez en saisissant " + SuppressionCompte.CONFIRMATION + "."));
            }
            return suppressions.trouver(moi.id())
                    .switchIfEmpty(Mono.defer(() -> versements.enCours(moi.id())
                            .flatMap(enCours -> enCours ? differer(moi.id()) : traitements.effectuer(moi.id()))));
        });
    }

    @Override
    public Mono<SuppressionCompte> suppression() {
        return comptePublic().flatMap(moi -> suppressions.trouver(moi.id()))
                .switchIfEmpty(Mono.error(new Erreurs.RessourceIntrouvable("Aucune demande de suppression en cours.")));
    }

    /** CU02 3a1 : versement en cours. Une requête simultanée arrivée la première donne la demande existante. */
    private Mono<SuppressionCompte> differer(String utilisateurId) {
        SuppressionCompte differee = SuppressionCompte.differee(utilisateurId,
                SuppressionCompte.Motif.VERSEMENT_EN_COURS, Horodatage.maintenant());
        return suppressions.inserer(differee)
                .flatMap(cree -> cree ? Mono.just(differee) : suppressions.trouver(utilisateurId));
    }

    private Mono<ConsentementEnregistre> existant(UtilisateurCourant moi) {
        return consentements.trouver(moi.id(), POLITIQUE, politique.version())
                .map(c -> new ConsentementEnregistre(c, false));
    }

    private Mono<UtilisateurCourant> comptePublic() {
        return contexte.utilisateur().flatMap(moi -> autorisations.appartenancesDe(moi.id()).hasElements()
                .flatMap(campus -> campus
                        ? Mono.error(new Erreurs.AccesRefuse("COMPTE_CAMPUS",
                                "Ces données relèvent de votre campus : adressez-vous à son administrateur."))
                        : Mono.just(moi)));
    }
}
