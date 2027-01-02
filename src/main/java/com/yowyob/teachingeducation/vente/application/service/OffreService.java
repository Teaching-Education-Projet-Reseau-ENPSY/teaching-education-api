package com.yowyob.teachingeducation.vente.application.service;

import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import com.yowyob.teachingeducation.vente.application.port.in.GererOffreUseCase;
import com.yowyob.teachingeducation.vente.application.port.out.CatalogueVenteRepositoryPort;
import com.yowyob.teachingeducation.vente.domain.OffreVendeur;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

/**
 * CU35 : le vendeur fixe les prix ; lecture publique de l'offre pour la fiche du cours. Un prix n'est
 * fixé que si l'organisation qui encaisse le cours a un portefeuille Yowyob (séquestre).
 */
@Service
public class OffreService implements GererOffreUseCase {

    private final ContexteRequete contexte;
    private final CatalogueVenteRepositoryPort catalogue;
    private final VendeurService vendeurs;
    private final HorlogeVente horloge;

    public OffreService(ContexteRequete contexte, CatalogueVenteRepositoryPort catalogue, VendeurService vendeurs,
            HorlogeVente horloge) {
        this.contexte = contexte;
        this.catalogue = catalogue;
        this.vendeurs = vendeurs;
        this.horloge = horloge;
    }

    @Override
    public Mono<OffreVendeur> fixer(UUID coursId, FixerOffreCommande commande) {
        return contexte.utilisateur()
                .flatMap(moi -> catalogue.cours(coursId)
                        .switchIfEmpty(Mono.error(ErreursVente::coursIntrouvable))
                        .flatMap(cours -> {
                            if (!cours.estVenduPar(moi.id())) {
                                return Mono.error(new Erreurs.AccesRefuse("Seul le vendeur du cours fixe ses prix."));
                            }
                            // Sans portefeuille, aucune vente ne pourrait lui verser sa part (séquestre).
                            return vendeurs.verifierAvantPrix(moi, cours)
                                    .then(catalogue.offre(coursId)).map(Optional::of).defaultIfEmpty(Optional.empty())
                                    .map(precedente -> OffreVendeur.fixer(cours, precedente.orElse(null),
                                            commande.unites(), commande.prixComplet(), commande.modeVente(),
                                            commande.apercus(), horloge.maintenant()))
                                    .flatMap(offre -> catalogue.ajouterOffre(offre)
                                            .flatMap(ajoutee -> ajoutee ? Mono.just(offre)
                                                    : Mono.error(new Erreurs.Conflit("OFFRE_MODIFIEE_EN_PARALLELE",
                                                            "L'offre vient d'être modifiée : rechargez-la avant de l'enregistrer."))));
                        }))
                .onErrorMap(ErreursVente::traduire);
    }

    @Override
    public Mono<OffrePublique> consulter(UUID coursId) {
        return catalogue.cours(coursId)
                .switchIfEmpty(Mono.error(ErreursVente::coursIntrouvable))
                .flatMap(cours -> catalogue.offre(coursId).map(Optional::of).defaultIfEmpty(Optional.empty())
                        .map(offre -> new OffrePublique(cours, offre.orElse(null),
                                cours.publie() && offre.map(o -> o.couvre(cours)).orElse(false))));
    }
}
