package com.yowyob.teachingeducation.vente.application.service;

import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import com.yowyob.teachingeducation.shared.securite.UtilisateurCourant;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import com.yowyob.teachingeducation.vente.application.port.in.GererVendeurUseCase;
import com.yowyob.teachingeducation.vente.application.port.out.OrganisationsPort;
import com.yowyob.teachingeducation.vente.application.port.out.PrestatairePaiementPort;
import com.yowyob.teachingeducation.vente.application.port.out.VendeurRepositoryPort;
import com.yowyob.teachingeducation.vente.domain.CompteVendeur;
import com.yowyob.teachingeducation.vente.domain.CoursVendable;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

/**
 * Organisation Yowyob qui encaisse un cours, et son portefeuille (docs/kernel/sequestre.md). Jamais
 * choisie librement par le vendeur :
 * <ul>
 *   <li>cours d'une institution : l'organisation Kernel de l'institution (port de M3) ;</li>
 *   <li>formateur indépendant : l'organisation du jeton de sa session (elle vient de YowAuth),
 *       retenue à son premier prix, à condition que ce ne soit pas celle d'une institution.</li>
 * </ul>
 * Le portefeuille est vérifié à chaque prix fixé, et de nouveau à chaque paiement.
 */
@Service
public class VendeurService implements GererVendeurUseCase {

    private static final Logger JOURNAL = LoggerFactory.getLogger(VendeurService.class);

    private final ContexteRequete contexte;
    private final VendeurRepositoryPort vendeurs;
    private final OrganisationsPort organisations;
    private final PrestatairePaiementPort prestataire;
    private final HorlogeVente horloge;

    VendeurService(ContexteRequete contexte, VendeurRepositoryPort vendeurs, OrganisationsPort organisations,
            PrestatairePaiementPort prestataire, HorlogeVente horloge) {
        this.contexte = contexte;
        this.vendeurs = vendeurs;
        this.organisations = organisations;
        this.prestataire = prestataire;
        this.horloge = horloge;
    }

    /** Organisation qui encaisse ce cours ; vide si elle n'est pas (encore) connue. */
    Mono<String> organisationDe(CoursVendable cours) {
        return cours.estIndependant()
                ? vendeurs.trouver(cours.vendeurId()).map(CompteVendeur::organisationId)
                : organisations.organisationDeLInstitution(cours.institutionId());
    }

    /**
     * Avant de fixer un prix : l'organisation du cours a un portefeuille. Pour un formateur indépendant
     * qui n'a encore rien vendu, l'organisation de sa session est vérifiée puis retenue.
     */
    Mono<Void> verifierAvantPrix(UtilisateurCourant moi, CoursVendable cours) {
        Mono<String> organisation = organisationDe(cours)
                .switchIfEmpty(Mono.defer(() -> cours.estIndependant() ? retenirOrganisationDeSession(moi)
                        : Mono.error(VendeurService::sansPortefeuille)));
        return organisation
                .flatMap(org -> prestataire.portefeuilleOrganisation(org)
                        .switchIfEmpty(Mono.error(VendeurService::sansPortefeuille)))
                .then();
    }

    private Mono<String> retenirOrganisationDeSession(UtilisateurCourant moi) {
        String organisation = moi.organisationKernel();
        if (organisation == null || organisation.isBlank()) {
            return Mono.error(new Erreurs.RegleMetier("ORGANISATION_ABSENTE",
                    "Votre session ne porte pas d'organisation Yowyob : reconnectez-vous à votre espace de formateur."));
        }
        return organisations.estUneInstitution(organisation)
                .flatMap(institution -> institution
                        ? Mono.<String>error(new Erreurs.RegleMetier("ORGANISATION_D_INSTITUTION",
                                "Vous êtes connecté avec l'organisation d'une institution : pour vendre vos propres "
                                        + "cours, connectez-vous à votre organisation personnelle."))
                        : prestataire.portefeuilleOrganisation(organisation)
                                .switchIfEmpty(Mono.error(VendeurService::sansPortefeuille))
                                .flatMap(portefeuille -> vendeurs.enregistrer(new CompteVendeur(moi.id(), organisation,
                                        portefeuille, horloge.maintenant())))
                                .thenReturn(organisation));
    }

    @Override
    public Mono<CompteVendeur> monCompte() {
        return contexte.utilisateur()
                .flatMap(moi -> vendeurs.trouver(moi.id()))
                .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable(
                        "Aucune organisation retenue : elle l'est à votre premier prix de formateur indépendant.")));
    }

    @Override
    public Mono<Boolean> peutVendre(String vendeurId, UUID institutionId) {
        Mono<String> organisation = institutionId == null
                ? vendeurs.trouver(vendeurId).map(CompteVendeur::organisationId)
                : organisations.organisationDeLInstitution(institutionId);
        return organisation
                .flatMap(org -> prestataire.portefeuilleOrganisation(org).hasElement())
                .defaultIfEmpty(false)
                .onErrorResume(e -> {
                    JOURNAL.warn("Portefeuille du vendeur {} invérifiable : {}", vendeurId, e.toString());
                    return Mono.just(false);
                });
    }

    static Erreurs.RegleMetier sansPortefeuille() {
        return new Erreurs.RegleMetier("VENDEUR_SANS_PORTEFEUILLE",
                "L'organisation qui encaisse ce cours n'a pas de portefeuille Yowyob : ouvrez-le avant de vendre.");
    }
}
