package com.yowyob.teachingeducation.vente.application.service;

import com.yowyob.teachingeducation.plateforme.application.port.in.LireParametresCommerciauxUseCase;
import com.yowyob.teachingeducation.shared.autorisation.application.port.in.GererAutorisationsUseCase;
import com.yowyob.teachingeducation.shared.autorisation.domain.Appartenance;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.autorisation.domain.RolePlateforme;
import com.yowyob.teachingeducation.shared.evenement.EvenementAPublier;
import com.yowyob.teachingeducation.shared.evenement.PublicationEvenements;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.vente.VenteProperties;
import com.yowyob.teachingeducation.vente.application.port.out.AnonymisationRepositoryPort;
import com.yowyob.teachingeducation.vente.application.port.out.CatalogueVenteRepositoryPort;
import com.yowyob.teachingeducation.vente.application.port.out.CommandeRepositoryPort;
import com.yowyob.teachingeducation.vente.application.port.out.DevisRepositoryPort;
import com.yowyob.teachingeducation.vente.application.port.out.FactureRepositoryPort;
import com.yowyob.teachingeducation.vente.application.port.out.OrganisationsPort;
import com.yowyob.teachingeducation.vente.application.port.out.PaiementRepositoryPort;
import com.yowyob.teachingeducation.vente.application.port.out.PrestatairePaiementPort;
import com.yowyob.teachingeducation.vente.application.port.out.VendeurRepositoryPort;
import com.yowyob.teachingeducation.vente.domain.Commande;
import com.yowyob.teachingeducation.vente.domain.CompteVendeur;
import com.yowyob.teachingeducation.vente.domain.CoursVendable;
import com.yowyob.teachingeducation.vente.domain.DefiPaiement;
import com.yowyob.teachingeducation.vente.domain.DevisAchat;
import com.yowyob.teachingeducation.vente.domain.EtatCommande;
import com.yowyob.teachingeducation.vente.domain.EtatPaiement;
import com.yowyob.teachingeducation.vente.domain.Facture;
import com.yowyob.teachingeducation.vente.domain.LigneCommande;
import com.yowyob.teachingeducation.vente.domain.OffreVendeur;
import com.yowyob.teachingeducation.vente.domain.Paiement;
import com.yowyob.teachingeducation.vente.domain.Sequestre;
import com.yowyob.teachingeducation.vente.domain.SituationAcheteur;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import org.mockito.ArgumentMatchers;
import org.mockito.Mockito;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Le module vente câblé sur des ports en mémoire, un Kernel simulé réglable et une horloge réglable. */
class VenteEnMemoire {

    final HorlogeReglable horloge = new HorlogeReglable(Instant.parse("2027-01-10T09:00:00Z"));
    final HorlogeVente horlogeVente = new HorlogeVente(horloge);
    final VenteProperties proprietes = proprietes(VenteProperties.ModePaiement.SIMULE);

    final FauxCatalogue catalogue = new FauxCatalogue();
    final FauxDevis devis = new FauxDevis();
    final FaussesCommandes commandes = new FaussesCommandes();
    final FauxPaiements paiements = new FauxPaiements();
    final FauxVendeurs vendeurs = new FauxVendeurs();
    final FaussesOrganisations organisations = new FaussesOrganisations();
    final FaussesFactures factures = new FaussesFactures();
    final KernelSimule kernel = new KernelSimule();
    final FausseBoiteEnvoi evenements = new FausseBoiteEnvoi();
    final TransactionalOperator transaction = transactionSansEffet();
    final ContexteRequete contexte = new ContexteRequete(new FaussesAutorisations());
    /** Commission de la plateforme : 5 % (exemple de docs/kernel/sequestre.md). */
    final LireParametresCommerciauxUseCase parametres = Mockito.mock(LireParametresCommerciauxUseCase.class);

    final ReglementCommandes reglement = new ReglementCommandes(commandes, paiements, factures, catalogue, evenements,
            transaction, horlogeVente);
    final VendeurService vendeursService = new VendeurService(contexte, vendeurs, organisations, kernel, horlogeVente);
    final OffreService offres = new OffreService(contexte, catalogue, vendeursService, horlogeVente);
    final AchatService achats = new AchatService(contexte, catalogue, devis, commandes, factures, reglement,
            transaction, proprietes, horlogeVente);
    final PaiementService paiementsService = paiementService(proprietes);
    final FausseAnonymisation anonymisation = new FausseAnonymisation(commandes, paiements, devis);
    final CatalogueVenteService suiviCatalogue = new CatalogueVenteService(catalogue, anonymisation);

    static VenteProperties proprietes(VenteProperties.ModePaiement mode) {
        return new VenteProperties(Duration.ofMinutes(15), Duration.ofHours(24), Duration.ofMinutes(5),
                Duration.ofMinutes(2), mode, null, null, null, null, null, null, null, null, null, false);
    }

    PaiementService paiementService(VenteProperties avec) {
        return new PaiementService(contexte, commandes, paiements, catalogue, vendeursService, kernel, parametres,
                reglement, avec, horlogeVente);
    }

    VenteEnMemoire() {
        commandes.paiements = paiements;
        paiements.commandes = commandes;
        Mockito.when(parametres.commissionPourcent(ArgumentMatchers.any()))
                .thenReturn(Mono.just(new BigDecimal("5")));
    }

    // ------------------------------------------------------------------ horloge

    static final class HorlogeReglable extends Clock {
        private volatile Instant maintenant;

        HorlogeReglable(Instant depart) {
            this.maintenant = depart;
        }

        void avancer(Duration duree) {
            maintenant = maintenant.plus(duree);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return maintenant;
        }
    }

    // ------------------------------------------------------------------ ports

    static final class FauxCatalogue implements CatalogueVenteRepositoryPort {
        final Map<UUID, CoursVendable> cours = new ConcurrentHashMap<>();
        final Map<UUID, List<OffreVendeur>> offres = new ConcurrentHashMap<>();
        final Map<UUID, Integer> retraits = new ConcurrentHashMap<>();

        @Override
        public Mono<CoursVendable> cours(UUID coursId) {
            return Mono.justOrEmpty(cours.get(coursId));
        }

        @Override
        public Mono<Void> enregistrerCours(CoursVendable c) {
            return Mono.fromRunnable(() -> {
                boolean retire = retraits.getOrDefault(c.coursId(), -1) >= c.version();
                CoursVendable projete = new CoursVendable(c.coursId(), c.vendeurId(), c.version(), c.publie() && !retire,
                        c.unites(), c.institutionId());
                cours.merge(c.coursId(), projete, (ancien, nouveau) -> ancien.version() <= nouveau.version() ? nouveau : ancien);
            });
        }

        @Override
        public Mono<Void> retirerCours(UUID coursId, int version) {
            return Mono.fromRunnable(() -> {
                retraits.merge(coursId, version, Math::max);
                cours.computeIfPresent(coursId, (id, c) -> c.version() <= version
                        ? new CoursVendable(id, c.vendeurId(), c.version(), false, c.unites(), c.institutionId()) : c);
            });
        }

        @Override
        public Mono<OffreVendeur> offre(UUID coursId) {
            return Mono.justOrEmpty(offres.getOrDefault(coursId, List.of()).stream()
                    .max(Comparator.comparingInt(OffreVendeur::version)));
        }

        @Override
        public Mono<Boolean> ajouterOffre(OffreVendeur offre) {
            return Mono.fromCallable(() -> {
                List<OffreVendeur> versions = offres.computeIfAbsent(offre.coursId(), id -> new CopyOnWriteArrayList<>());
                if (versions.stream().anyMatch(o -> o.version() == offre.version())) {
                    return false;
                }
                versions.add(offre);
                return true;
            });
        }
    }

    static final class FauxDevis implements DevisRepositoryPort {
        final Map<UUID, DevisAchat> lignes = new ConcurrentHashMap<>();

        @Override
        public Mono<DevisAchat> enregistrer(DevisAchat d) {
            lignes.put(d.id(), d);
            return Mono.just(d);
        }

        @Override
        public Mono<DevisAchat> trouver(UUID devisId, String acheteurId) {
            return Mono.justOrEmpty(lignes.get(devisId)).filter(d -> d.acheteurId().equals(acheteurId));
        }
    }

    static final class FaussesCommandes implements CommandeRepositoryPort {
        final Map<UUID, Commande> lignes = new ConcurrentHashMap<>();
        FauxPaiements paiements;
        final AtomicInteger verrous = new AtomicInteger();
        /** Clé : acheteur + cours ; valeur : commande en attente qui le réserve. */
        final Map<String, UUID> reservations = new ConcurrentHashMap<>();

        @Override
        public Mono<Boolean> inserer(Commande c) {
            return Mono.fromCallable(() -> {
                if (lignes.values().stream().anyMatch(x -> x.devisId().equals(c.devisId()))) {
                    return false;
                }
                lignes.put(c.id(), c);
                return true;
            });
        }

        @Override
        public Mono<Commande> trouver(UUID commandeId, String acheteurId) {
            return trouver(commandeId).filter(c -> c.acheteurId().equals(acheteurId));
        }

        @Override
        public Mono<Commande> trouver(UUID commandeId) {
            return Mono.justOrEmpty(lignes.get(commandeId));
        }

        @Override
        public Mono<Commande> parDevis(UUID devisId, String acheteurId) {
            return Mono.justOrEmpty(lignes.values().stream()
                    .filter(c -> c.devisId().equals(devisId) && c.acheteurId().equals(acheteurId)).findFirst());
        }

        @Override
        public Flux<Commande> page(String acheteurId, PageDemandee page) {
            return Flux.fromIterable(lignes.values()).filter(c -> c.acheteurId().equals(acheteurId))
                    .sort(Comparator.comparing(Commande::creeLe).reversed())
                    .skip(page.decalage()).take(page.taille());
        }

        @Override
        public Mono<Long> compter(String acheteurId) {
            return Flux.fromIterable(lignes.values()).filter(c -> c.acheteurId().equals(acheteurId)).count();
        }

        @Override
        public synchronized Mono<Boolean> changerEtat(Commande nouvelle, EtatCommande attendu) {
            Commande actuelle = lignes.get(nouvelle.id());
            if (actuelle == null || actuelle.etat() != attendu) {
                return Mono.just(false);
            }
            lignes.put(nouvelle.id(), nouvelle);
            return Mono.just(true);
        }

        @Override
        public Flux<Commande> perimees(Instant maintenant, int lot) {
            return Flux.fromIterable(lignes.values()).filter(c -> c.estPerimee(maintenant)).take(lot);
        }

        @Override
        public Mono<SituationAcheteur> situation(String acheteurId, UUID coursId) {
            return Mono.fromSupplier(() -> {
                Set<UUID> detenues = new HashSet<>();
                long paye = 0;
                boolean complet = false;
                for (Commande c : lignes.values()) {
                    if (c.acheteurId().equals(acheteurId) && c.etat() == EtatCommande.PAYEE) {
                        for (LigneCommande l : c.lignes()) {
                            if (l.coursId().equals(coursId)) {
                                detenues.addAll(l.uniteIds());
                                paye += l.montant();
                                complet |= l.coursComplet();
                            }
                        }
                    }
                }
                return new SituationAcheteur(acheteurId, coursId, detenues, paye, complet);
            });
        }

        @Override
        public synchronized Mono<Void> reserver(String acheteurId, Set<UUID> cours, UUID commandeId) {
            for (UUID c : cours) {
                UUID existante = reservations.get(acheteurId + c);
                if (existante != null && !existante.equals(commandeId)) {
                    // En base, l'erreur annule la transaction : la commande insérée juste avant disparaît.
                    lignes.remove(commandeId);
                    return Mono.error(new Erreurs.Conflit("COMMANDE_EN_COURS", "Commande en attente sur ce cours."));
                }
            }
            cours.forEach(c -> reservations.put(acheteurId + c, commandeId));
            return Mono.empty();
        }

        @Override
        public Mono<Void> liberer(UUID commandeId) {
            return Mono.fromRunnable(() -> reservations.values().removeIf(commandeId::equals));
        }
    
        @Override
        public Mono<Void> verrouiller(String acheteurId) {
            return Mono.fromRunnable(verrous::incrementAndGet);
        }

        @Override
        public Flux<Commande> achatsRetenus(String acheteurId, UUID commandeExclue) {
            return Flux.fromIterable(paiements.lignes.values())
                    .filter(p -> p.acheteurId().equals(acheteurId) && !p.commandeId().equals(commandeExclue)
                            && (p.etat() == EtatPaiement.LIBERATION || p.etat() == EtatPaiement.LIBERE))
                    .map(p -> lignes.get(p.commandeId()))
                    .filter(Objects::nonNull);
        }
    }

    static final class FauxPaiements implements PaiementRepositoryPort {
        final Map<UUID, Paiement> lignes = new ConcurrentHashMap<>();
        FaussesCommandes commandes;
        final Map<UUID, Instant> verifications = new ConcurrentHashMap<>();

        @Override
        public synchronized Mono<Boolean> preparer(Paiement p) {
            Paiement actuel = lignes.values().stream().filter(x -> x.commandeId().equals(p.commandeId())).findFirst()
                    .orElse(null);
            if (actuel != null && !actuel.preparable()) {
                return Mono.just(false);
            }
            if (actuel != null) {
                lignes.remove(actuel.id());
                verifications.remove(actuel.id());
            }
            lignes.put(p.id(), p);
            return Mono.just(true);
        }

        @Override
        public Mono<Paiement> trouver(UUID paiementId, String acheteurId) {
            return trouver(paiementId).filter(p -> p.acheteurId().equals(acheteurId));
        }

        @Override
        public Mono<Paiement> trouver(UUID paiementId) {
            return Mono.fromSupplier(() -> lignes.get(paiementId));
        }

        @Override
        public Mono<Paiement> parCommande(UUID commandeId) {
            return Mono.fromSupplier(() -> lignes.values().stream().filter(p -> p.commandeId().equals(commandeId))
                    .findFirst().orElse(null));
        }

        @Override
        public synchronized Mono<Boolean> changerEtat(Paiement nouveau, Set<EtatPaiement> attendus) {
            Paiement actuel = lignes.get(nouveau.id());
            if (actuel == null || !attendus.contains(actuel.etat())) {
                return Mono.just(false);
            }
            lignes.put(nouveau.id(), nouveau);
            return Mono.just(true);
        }

        @Override
        public Mono<Void> marquerVerifie(UUID paiementId, Instant le) {
            return Mono.fromRunnable(() -> verifications.put(paiementId, le));
        }

        @Override
        public Flux<Paiement> aRattraper(Instant soumisAvant, Instant decideAvant, int lot) {
            return Flux.fromIterable(new ArrayList<>(lignes.values()))
                    .filter(p -> p.etat() == EtatPaiement.EN_COURS && !p.enCoursDepuis().isAfter(soumisAvant)
                            || (p.etat() == EtatPaiement.TENU || p.etat() == EtatPaiement.LIBERATION
                                    || p.etat() == EtatPaiement.REMBOURSEMENT)
                                    && !(p.tenuLe() != null ? p.tenuLe() : p.enCoursDepuis()).isAfter(decideAvant))
                    .sort(Comparator.comparing((Paiement p) -> verifications.getOrDefault(p.id(), Instant.MIN)))
                    .take(lot);
        }

        @Override
        public Flux<Paiement> parEtat(EtatPaiement etat, PageDemandee page) {
            return Flux.fromIterable(lignes.values()).filter(p -> p.etat() == etat).skip(page.decalage())
                    .take(page.taille());
        }

        @Override
        public Mono<Long> compterParEtat(EtatPaiement etat) {
            return Flux.fromIterable(lignes.values()).filter(p -> p.etat() == etat).count();
        }
    }

    /** Organisations des institutions (port de M3). */
    static final class FaussesOrganisations implements OrganisationsPort {
        final Map<UUID, String> parInstitution = new ConcurrentHashMap<>();

        @Override
        public Mono<String> organisationDeLInstitution(UUID institutionId) {
            return Mono.justOrEmpty(parInstitution.get(institutionId));
        }

        @Override
        public Mono<Boolean> estUneInstitution(String organisationId) {
            return Mono.just(parInstitution.containsValue(organisationId));
        }
    }

    static final class FauxVendeurs implements VendeurRepositoryPort {
        final Map<String, CompteVendeur> comptes = new ConcurrentHashMap<>();

        @Override
        public Mono<CompteVendeur> trouver(String vendeurId) {
            return Mono.justOrEmpty(comptes.get(vendeurId));
        }

        @Override
        public Mono<Void> enregistrer(CompteVendeur compte) {
            return Mono.fromRunnable(() -> comptes.put(compte.vendeurId(), compte));
        }
    }

    static final class FaussesFactures implements FactureRepositoryPort {
        final Map<UUID, Facture> parCommande = new ConcurrentHashMap<>();
        final AtomicLong sequence = new AtomicLong();

        @Override
        public Mono<Long> prochainNumero() {
            return Mono.fromSupplier(sequence::incrementAndGet);
        }

        @Override
        public Mono<Boolean> inserer(Facture f) {
            return Mono.fromCallable(() -> parCommande.putIfAbsent(f.commandeId(), f) == null);
        }

        @Override
        public Mono<Facture> parCommande(UUID commandeId, String acheteurId) {
            return Mono.justOrEmpty(parCommande.get(commandeId)).filter(f -> f.acheteurId().equals(acheteurId));
        }
    }

    /**
     * Kernel simulé réglable, au format du séquestre : scénario de la mise en séquestre, pannes de
     * relecture et de libération, compteurs d'appels. Garde les séquestres par commande, comme le Kernel.
     */
    static final class KernelSimule implements PrestatairePaiementPort {

        enum Scenario { TENU, CODE_REFUSE, SOLDE_INSUFFISANT, REFUS_INCONNU, REPONSE_PERDUE, REPONSE_PERDUE_ETAT_INCONNU,
            PANNE_AVANT }

        volatile Scenario scenario = Scenario.TENU;
        volatile boolean relectureEnPanne;
        /** La relecture ne tombe en panne qu'après une mise en séquestre (pas celle qui la précède). */
        volatile boolean relectureEnPanneApresCreation;
        /** La libération a lieu mais sa réponse se perd (une fois). */
        volatile boolean reponseLiberationPerdue;
        volatile boolean liberationEnPanne;
        /** Le Kernel crée le séquestre avec une part vendeur décalée de ce montant (parts discordantes). */
        volatile long decalagePartVendeur;
        /** Le séquestre relu par son identifiant est dans un état non reconnu. */
        volatile boolean etatReluInconnu;
        final Set<String> organisationsSansPortefeuille = ConcurrentHashMap.newKeySet();
        final Map<UUID, Sequestre> parCommande = new ConcurrentHashMap<>();
        final Map<String, UUID> commandeDe = new ConcurrentHashMap<>();
        final List<Map<String, Object>> demandesDeCode = new CopyOnWriteArrayList<>();
        final AtomicInteger creations = new AtomicInteger();
        final AtomicInteger relectures = new AtomicInteger();
        final AtomicInteger liberations = new AtomicInteger();
        final AtomicInteger remboursements = new AtomicInteger();

        @Override
        public Mono<String> portefeuilleAcheteur(String jetonAcheteur) {
            return Mono.just("w-acheteur");
        }

        @Override
        public Mono<String> portefeuilleOrganisation(String organisationId) {
            return organisationsSansPortefeuille.contains(organisationId) ? Mono.empty()
                    : Mono.just("w-" + organisationId);
        }

        @Override
        public Mono<DefiPaiement> demanderCode(Paiement p, String jetonAcheteur) {
            demandesDeCode.add(Map.of("commande", p.commandeId(), "vendeur", p.parts().partVendeur(), "plateforme",
                    p.parts().partPlateforme(), "portefeuilleVendeur", p.portefeuilles().vendeur()));
            return Mono.just(new DefiPaiement("defi-" + demandesDeCode.size(), 300L, null));
        }

        @Override
        public Mono<Sequestre> creerSequestre(Paiement p, String jetonDefi, String code, String jetonAcheteur) {
            return Mono.defer(() -> {
                creations.incrementAndGet();
                return switch (scenario) {
                    case CODE_REFUSE -> Mono.error(new EchecPrestataire(true, Paiement.CODE_REFUSE, "code", null));
                    case SOLDE_INSUFFISANT -> Mono.error(new EchecPrestataire(true, Paiement.SOLDE_INSUFFISANT,
                            "solde", null));
                    case REFUS_INCONNU -> Mono.error(new EchecPrestataire(true, Paiement.REFUSE, "400", null));
                    case PANNE_AVANT -> Mono.error(new EchecPrestataire(false, null, "délai dépassé", null));
                    case REPONSE_PERDUE_ETAT_INCONNU -> {
                        Sequestre s = new Sequestre("esc-" + UUID.randomUUID(), Sequestre.Statut.INCONNU, "PENDING",
                                p.montant(), null, null);
                        parCommande.put(p.commandeId(), s);
                        commandeDe.put(s.id(), p.commandeId());
                        yield Mono.error(new EchecPrestataire(false, null, "délai dépassé", null));
                    }
                    case REPONSE_PERDUE -> {
                        tenir(p);
                        yield Mono.error(new EchecPrestataire(false, null, "délai dépassé", null));
                    }
                    case TENU -> Mono.just(tenir(p));
                };
            });
        }

        /** Un second séquestre pour la même commande est refusé par le Kernel simulé (question 4 de M1). */
        Sequestre tenir(Paiement p) {
            return parCommande.computeIfAbsent(p.commandeId(), c -> {
                Sequestre s = new Sequestre("esc-" + UUID.randomUUID(), Sequestre.Statut.TENU, "HELD", p.montant(),
                        p.parts().partVendeur() + decalagePartVendeur, p.parts().partPlateforme());
                commandeDe.put(s.id(), c);
                return s;
            });
        }

        @Override
        public Mono<Sequestre> sequestreDe(UUID commandeId) {
            relectures.incrementAndGet();
            boolean panne = relectureEnPanne || relectureEnPanneApresCreation && creations.get() > 0;
            return panne ? Mono.error(new IllegalStateException("Kernel injoignable"))
                    : Mono.justOrEmpty(parCommande.get(commandeId));
        }

        @Override
        public Mono<Sequestre> sequestre(String id) {
            relectures.incrementAndGet();
            if (relectureEnPanne) {
                return Mono.error(new IllegalStateException("Kernel injoignable"));
            }
            Sequestre s = parCommande.get(commandeDe.get(id));
            return Mono.justOrEmpty(s == null || !etatReluInconnu ? s
                    : new Sequestre(s.id(), Sequestre.Statut.INCONNU, "PENDING", s.montant(), null, null));
        }

        @Override
        public Mono<Sequestre> liberer(String id) {
            return Mono.defer(() -> {
                if (liberationEnPanne) {
                    return Mono.error(new EchecPrestataire(false, null, "Kernel injoignable", null));
                }
                liberations.incrementAndGet();
                Mono<Sequestre> resultat = changer(id, Sequestre.Statut.LIBERE);
                if (reponseLiberationPerdue) {
                    reponseLiberationPerdue = false;
                    return resultat.then(Mono.error(new EchecPrestataire(false, null, "réponse perdue", null)));
                }
                return resultat;
            });
        }

        @Override
        public Mono<Sequestre> rembourser(String id, String motif) {
            return Mono.defer(() -> {
                remboursements.incrementAndGet();
                return changer(id, Sequestre.Statut.REMBOURSE);
            });
        }

        @Override
        public Mono<Sequestre> geler(String id, String motif) {
            return changer(id, Sequestre.Statut.GELE);
        }

        /** Comme le Kernel : un séquestre libéré ou remboursé ne change plus (refus 409). */
        private Mono<Sequestre> changer(String id, Sequestre.Statut cible) {
            UUID commande = commandeDe.get(id);
            Sequestre s = commande == null ? null : parCommande.get(commande);
            if (s == null) {
                return Mono.error(new EchecPrestataire(true, null, "inconnu", null));
            }
            if (s.statut() == Sequestre.Statut.LIBERE || s.statut() == Sequestre.Statut.REMBOURSE) {
                return Mono.error(new EchecPrestataire(true, null, "déjà " + s.statut(), null));
            }
            Sequestre nouveau = new Sequestre(id, cible, cible.name(), s.montant(), s.partVendeur(), s.partPlateforme());
            parCommande.put(commande, nouveau);
            return Mono.just(nouveau);
        }
    }

    static final class FausseAnonymisation implements AnonymisationRepositoryPort {
        private final FaussesCommandes commandes;
        private final FauxPaiements paiements;
        private final FauxDevis devis;

        FausseAnonymisation(FaussesCommandes commandes, FauxPaiements paiements, FauxDevis devis) {
            this.commandes = commandes;
            this.paiements = paiements;
            this.devis = devis;
        }

        @Override
        public Mono<Boolean> reglementEnCours(String acheteurId) {
            return Mono.fromSupplier(() -> commandes.lignes.values().stream()
                    .anyMatch(c -> c.acheteurId().equals(acheteurId) && (c.etat() == EtatCommande.EN_ATTENTE
                            || c.etat() == EtatCommande.PAIEMENT_EN_COURS))
                    || paiements.lignes.values().stream()
                    .anyMatch(p -> p.acheteurId().equals(acheteurId) && EtatPaiement.A_RATTRAPER.contains(p.etat())));
        }

        @Override
        public Mono<Void> anonymiser(String acheteurId, String alias) {
            return Mono.fromRunnable(() -> {
                commandes.lignes.replaceAll((id, c) -> c.acheteurId().equals(acheteurId)
                        ? new Commande(c.id(), alias, c.devisId(), c.etat(), c.lignes(), c.avoirUtilise(), c.creeLe(),
                                c.expireLe(), c.regleLe())
                        : c);
                paiements.lignes.replaceAll((id, p) -> p.acheteurId().equals(acheteurId)
                        ? new Paiement(p.id(), p.commandeId(), alias, p.vendeurId(), p.organisationVendeur(), p.parts(),
                                p.portefeuilles() == null ? null : new Paiement.Portefeuilles("anonyme",
                                        p.portefeuilles().vendeur(), p.portefeuilles().plateforme()), p.etat(), p.sequestreId(), p.motif(), p.creeLe(), p.enCoursDepuis(), p.tenuLe(),
                                p.libereLe(), p.rembourseLe())
                        : p);
                devis.lignes.values().removeIf(d -> d.acheteurId().equals(acheteurId));
            });
        }
    }

    static final class FausseBoiteEnvoi implements PublicationEvenements {
        final Map<String, EvenementAPublier> publies = new ConcurrentHashMap<>();

        @Override
        public Mono<Boolean> publier(EvenementAPublier e) {
            return Mono.fromCallable(() -> publies.putIfAbsent(e.cleIdempotence(), e) == null);
        }

        List<EvenementAPublier> deType(String type) {
            return new ArrayList<>(publies.values().stream().filter(e -> e.type().equals(type)).toList());
        }
    }

    /** Les tests de service ne vérifient pas les transactions (voir VenteIntegrationTest) : opérateur neutre. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static TransactionalOperator transactionSansEffet() {
        TransactionalOperator operateur = Mockito.mock(TransactionalOperator.class);
        Mockito.when(operateur.transactional(ArgumentMatchers.any(Mono.class))).thenAnswer(i -> i.getArgument(0));
        Mockito.when(operateur.transactional(ArgumentMatchers.any(Flux.class))).thenAnswer(i -> i.getArgument(0));
        return operateur;
    }

    static final class FaussesAutorisations implements GererAutorisationsUseCase {
        @Override
        public Mono<Set<RoleCampus>> rolesDans(String utilisateurId, UUID institutionId) {
            return Mono.just(Set.of());
        }

        @Override
        public Flux<String> utilisateursAyant(UUID institutionId, RoleCampus role) {
            return Flux.empty();
        }

        @Override
        public Flux<Appartenance> appartenancesDe(String utilisateurId) {
            return Flux.empty();
        }

        @Override
        public Mono<Void> attribuer(UUID institutionId, String utilisateurId, RoleCampus role) {
            return Mono.empty();
        }

        @Override
        public Mono<Void> retirer(UUID institutionId, String utilisateurId, RoleCampus role) {
            return Mono.empty();
        }

        @Override
        public Mono<Void> retirerDeInstitution(UUID institutionId, String utilisateurId) {
            return Mono.empty();
        }

        @Override
        public Mono<Set<RolePlateforme>> rolesPlateformeDe(String utilisateurId) {
            return Mono.just(utilisateurId.startsWith("admin") ? Set.of(RolePlateforme.ADMINISTRATEUR) : Set.<RolePlateforme>of());
        }

        @Override
        public Flux<String> utilisateursPlateforme(RolePlateforme role) {
            return Flux.empty();
        }

        @Override
        public Mono<Void> attribuerPlateforme(String utilisateurId, RolePlateforme role) {
            return Mono.empty();
        }

        @Override
        public Mono<Void> retirerPlateforme(String utilisateurId, RolePlateforme role) {
            return Mono.empty();
        }
    }
}
