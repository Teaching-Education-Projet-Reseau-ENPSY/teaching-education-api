package com.yowyob.teachingeducation.vente.application.service;

import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import com.yowyob.teachingeducation.vente.VenteProperties;
import com.yowyob.teachingeducation.vente.application.port.in.AcheterUseCase;
import com.yowyob.teachingeducation.vente.application.port.out.AvoirRepositoryPort;
import com.yowyob.teachingeducation.vente.application.port.out.CatalogueVenteRepositoryPort;
import com.yowyob.teachingeducation.vente.application.port.out.CommandeRepositoryPort;
import com.yowyob.teachingeducation.vente.application.port.out.DevisRepositoryPort;
import com.yowyob.teachingeducation.vente.application.port.out.FactureRepositoryPort;
import com.yowyob.teachingeducation.vente.application.port.out.PaiementRepositoryPort;
import com.yowyob.teachingeducation.vente.domain.Commande;
import com.yowyob.teachingeducation.vente.domain.CoursVendable;
import com.yowyob.teachingeducation.vente.domain.DevisAchat;
import com.yowyob.teachingeducation.vente.domain.EtatCommande;
import com.yowyob.teachingeducation.vente.domain.Facture;
import com.yowyob.teachingeducation.vente.domain.LigneDevis;
import com.yowyob.teachingeducation.vente.domain.MotifAvoir;
import com.yowyob.teachingeducation.vente.domain.MouvementAvoir;
import com.yowyob.teachingeducation.vente.domain.OffreVendeur;
import com.yowyob.teachingeducation.vente.domain.Paiement;
import com.yowyob.teachingeducation.vente.domain.SituationAcheteur;
import com.yowyob.teachingeducation.vente.domain.Tarification;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * CU28 (acheter des unités), CU29 (proposition du cours complet) et CU30 (passage au cours
 * complet). Toutes les routes sont celles d'un apprenant connecté ; chaque lecture filtre sur lui.
 */
@Service
public class AchatService implements AcheterUseCase {

    /** Nombre maximal de cours dans un panier. */
    public static final int ARTICLES_MAX = 20;

    private final ContexteRequete contexte;
    private final CatalogueVenteRepositoryPort catalogue;
    private final DevisRepositoryPort devis;
    private final CommandeRepositoryPort commandes;
    private final PaiementRepositoryPort paiements;
    private final AvoirRepositoryPort avoirs;
    private final FactureRepositoryPort factures;
    private final ReglementCommandes reglement;
    private final TransactionalOperator transaction;
    private final VenteProperties proprietes;
    private final HorlogeVente horloge;

    AchatService(ContexteRequete contexte, CatalogueVenteRepositoryPort catalogue, DevisRepositoryPort devis,
            CommandeRepositoryPort commandes, PaiementRepositoryPort paiements, AvoirRepositoryPort avoirs,
            FactureRepositoryPort factures, ReglementCommandes reglement, TransactionalOperator transaction,
            VenteProperties proprietes, HorlogeVente horloge) {
        this.contexte = contexte;
        this.catalogue = catalogue;
        this.devis = devis;
        this.commandes = commandes;
        this.paiements = paiements;
        this.avoirs = avoirs;
        this.factures = factures;
        this.reglement = reglement;
        this.transaction = transaction;
        this.proprietes = proprietes;
        this.horloge = horloge;
    }

    // ------------------------------------------------------------------ devis (CU28 étape 2)

    @Override
    public Mono<DevisAchat> etablirDevis(EtablirDevisCommande commande) {
        return contexte.utilisateur()
                .flatMap(moi -> {
                    List<Article> articles = commande.articles() == null ? List.of() : commande.articles();
                    if (articles.isEmpty() || articles.size() > ARTICLES_MAX) {
                        return Mono.error(new Erreurs.RequeteInvalide("PANIER_INVALIDE",
                                "Le panier contient de 1 à " + ARTICLES_MAX + " cours."));
                    }
                    Set<UUID> vus = new HashSet<>();
                    for (Article a : articles) {
                        if (a.coursId() == null || !vus.add(a.coursId())) {
                            return Mono.error(new Erreurs.RequeteInvalide("PANIER_INVALIDE",
                                    "Chaque cours apparaît une seule fois dans le panier."));
                        }
                    }
                    return Flux.fromIterable(articles)
                            .concatMap(a -> ligne(moi.id(), a))
                            .collectList()
                            .map(lignes -> DevisAchat.nouveau(moi.id(), lignes, horloge.maintenant(),
                                    proprietes.prixGaranti()))
                            .flatMap(devis::enregistrer);
                })
                .onErrorMap(ErreursVente::traduire);
    }

    private Mono<LigneDevis> ligne(String acheteurId, Article article) {
        UUID coursId = article.coursId();
        return Mono.zip(
                        catalogue.cours(coursId).switchIfEmpty(Mono.error(ErreursVente::coursIntrouvable)),
                        catalogue.offre(coursId).map(Optional::of).defaultIfEmpty(Optional.empty()),
                        commandes.situation(acheteurId, coursId))
                .flatMap(t -> {
                    CoursVendable cours = t.getT1();
                    SituationAcheteur situation = t.getT3();
                    if (!cours.publie()) {
                        return Mono.error(new Erreurs.RegleMetier("COURS_NON_DISPONIBLE",
                                "Ce cours n'est plus en vente."));
                    }
                    if (cours.estVenduPar(acheteurId)) {
                        return Mono.error(new Erreurs.RegleMetier("PROPRE_COURS",
                                "Vous ne pouvez pas acheter votre propre cours."));
                    }
                    OffreVendeur offre = t.getT2().filter(o -> o.couvre(cours)).orElse(null);
                    if (offre == null) {
                        return Mono.error(new Erreurs.RegleMetier("OFFRE_INDISPONIBLE",
                                "Le vendeur n'a pas encore fixé le prix de toutes les unités de ce cours."));
                    }
                    Set<UUID> panier = new HashSet<>();
                    if (article.coursComplet()) {
                        panier.addAll(cours.unites());
                        panier.removeAll(situation.pour(cours).detenues());
                    } else if (article.uniteIds() != null) {
                        panier.addAll(article.uniteIds());
                    }
                    if (panier.isEmpty()) {
                        return Mono.error(article.coursComplet()
                                ? new Erreurs.RegleMetier("ARTICLE_DEJA_POSSEDE", "Vous détenez déjà tout ce cours.")
                                : new Erreurs.RequeteInvalide("PANIER_INVALIDE",
                                        "Choisissez au moins une unité, ou le cours complet."));
                    }
                    return Mono.just(LigneDevis.depuis(cours, offre, situation, panier, article.coursComplet()));
                });
    }

    @Override
    public Mono<DevisAchat> consulterDevis(UUID devisId) {
        return contexte.utilisateur()
                .flatMap(moi -> devis.trouver(devisId, moi.id()))
                .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Devis introuvable.")));
    }

    // ------------------------------------------------------------------ commande (CU28 étape 3)

    @Override
    public Mono<CommandePassee> passerCommande(UUID devisId) {
        return contexte.utilisateur()
                .flatMap(moi -> devis.trouver(devisId, moi.id())
                        .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Devis introuvable.")))
                        .flatMap(d -> commandes.parDevis(devisId, moi.id())
                                .map(existante -> new CommandePassee(existante, false))
                                .switchIfEmpty(Mono.defer(() -> creer(d)))))
                .onErrorMap(ErreursVente::traduire);
    }

    private Mono<CommandePassee> creer(DevisAchat d) {
        Instant maintenant = horloge.maintenant();
        if (d.estExpire(maintenant)) {
            return Mono.error(new Erreurs.Conflit("PRIX_GARANTI_EXPIRE",
                    "Le prix garanti a expiré : demandez un nouveau devis."));
        }
        Mono<Void> controles = Flux.fromIterable(d.lignes())
                .concatMap(l -> Mono.zip(
                                catalogue.cours(l.coursId()).map(CoursVendable::publie).defaultIfEmpty(false),
                                commandes.situation(d.acheteurId(), l.coursId()))
                        .flatMap(t -> {
                            if (!t.getT1()) {
                                return Mono.error(new Erreurs.RegleMetier("COURS_NON_DISPONIBLE",
                                        "Un cours de votre panier n'est plus en vente."));
                            }
                            if (!t.getT2().empreinte().equals(l.empreinteDroits())) {
                                return Mono.error(new Erreurs.Conflit("DROITS_MODIFIES",
                                        "Vos achats ont changé depuis le devis : demandez un nouveau devis."));
                            }
                            return Mono.empty();
                        }))
                .then();

        Mono<CommandePassee> enregistrement = avoirs.verrouiller(d.acheteurId())
                .then(avoirs.solde(d.acheteurId()))
                .flatMap(solde -> {
                    Commande commande = Commande.depuis(d, solde, maintenant, proprietes.expirationCommande());
                    return commandes.inserer(commande).flatMap(inseree -> inseree
                            ? enregistrer(commande, maintenant).map(c -> new CommandePassee(c, true))
                            : commandes.parDevis(d.id(), d.acheteurId()).map(c -> new CommandePassee(c, false)));
                });
        return controles.then(transaction.transactional(enregistrement));
    }

    /** Réservation des unités, déduction de l'avoir, et règlement immédiat si l'avoir couvre tout. */
    private Mono<Commande> enregistrer(Commande commande, Instant maintenant) {
        Mono<Void> avoir = commande.avoirUtilise() > 0
                ? avoirs.enregistrer(MouvementAvoir.commande(commande.acheteurId(), commande.avoirUtilise(),
                        commande.id(), MotifAvoir.UTILISATION, maintenant)).then()
                : Mono.empty();
        Mono<Commande> reglee = commande.montantAPayer() == 0
                ? Mono.defer(() -> {
                    Paiement parAvoir = Paiement.parAvoir(commande, maintenant);
                    return paiements.inserer(parAvoir)
                            .then(reglement.regler(commande, parAvoir, maintenant))
                            // Relue APRÈS le règlement : sans defer, la lecture serait préparée avant.
                            .then(Mono.defer(() -> commandes.trouver(commande.id())));
                })
                : Mono.just(commande);
        return commandes.reserver(commande.acheteurId(), commande.cours(), commande.id())
                .then(avoir)
                .then(reglee);
    }

    // ------------------------------------------------------------------ lectures

    @Override
    public Mono<Commande> consulterCommande(UUID commandeId) {
        return contexte.utilisateur()
                .flatMap(moi -> commandes.trouver(commandeId, moi.id()))
                .switchIfEmpty(Mono.error(ErreursVente::commandeIntrouvable));
    }

    @Override
    public Mono<PageReponse<Commande>> mesCommandes(PageDemandee page) {
        return contexte.utilisateur()
                .flatMap(moi -> PageReponse.de(commandes.page(moi.id(), page), commandes.compter(moi.id()), page));
    }

    @Override
    public Mono<Facture> facture(UUID commandeId) {
        return contexte.utilisateur()
                .flatMap(moi -> commandes.trouver(commandeId, moi.id())
                        .switchIfEmpty(Mono.error(ErreursVente::commandeIntrouvable))
                        .flatMap(c -> c.etat() == EtatCommande.PAYEE
                                ? factures.parCommande(commandeId, moi.id())
                                : Mono.error(new Erreurs.RegleMetier("FACTURE_INDISPONIBLE",
                                        "La facture est émise à la confirmation du paiement."))))
                .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Facture introuvable.")));
    }

    @Override
    public Mono<MaSituation> situation(UUID coursId) {
        return contexte.utilisateur()
                .flatMap(moi -> Mono.zip(
                        commandes.situation(moi.id(), coursId),
                        catalogue.cours(coursId).map(Optional::of).defaultIfEmpty(Optional.empty()),
                        catalogue.offre(coursId).map(Optional::of).defaultIfEmpty(Optional.empty())))
                .map(t -> {
                    Optional<CoursVendable> cours = t.getT2();
                    SituationAcheteur s = cours.map(t.getT1()::pour).orElse(t.getT1());
                    Long complement = t.getT3()
                            .filter(o -> cours.map(o::couvre).orElse(false))
                            .map(o -> Tarification.complementCoursComplet(o.offre(), s.detenues(), s.dejaPaye()))
                            .orElse(null);
                    boolean complet = s.coursComplet()
                            || cours.map(c -> !c.unites().isEmpty() && s.detenues().containsAll(c.unites()))
                                    .orElse(false);
                    return new MaSituation(s, complement, complet);
                });
    }

    @Override
    public Mono<Long> soldeAvoir() {
        return contexte.utilisateur().flatMap(moi -> avoirs.solde(moi.id()));
    }
}
