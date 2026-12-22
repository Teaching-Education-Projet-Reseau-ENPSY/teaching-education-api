package com.yowyob.teachingeducation.vente.application.service;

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
import com.yowyob.teachingeducation.vente.application.port.out.AvoirRepositoryPort;
import com.yowyob.teachingeducation.vente.application.port.out.CatalogueVenteRepositoryPort;
import com.yowyob.teachingeducation.vente.application.port.out.CommandeRepositoryPort;
import com.yowyob.teachingeducation.vente.application.port.out.DevisRepositoryPort;
import com.yowyob.teachingeducation.vente.application.port.out.FactureRepositoryPort;
import com.yowyob.teachingeducation.vente.application.port.out.PaiementRepositoryPort;
import com.yowyob.teachingeducation.vente.application.port.out.PrestatairePaiementPort;
import com.yowyob.teachingeducation.vente.domain.Commande;
import com.yowyob.teachingeducation.vente.domain.CoursVendable;
import com.yowyob.teachingeducation.vente.domain.DevisAchat;
import com.yowyob.teachingeducation.vente.domain.EtatCommande;
import com.yowyob.teachingeducation.vente.domain.EtatPaiement;
import com.yowyob.teachingeducation.vente.domain.EtatPrestataire;
import com.yowyob.teachingeducation.vente.domain.Facture;
import com.yowyob.teachingeducation.vente.domain.LigneCommande;
import com.yowyob.teachingeducation.vente.domain.MouvementAvoir;
import com.yowyob.teachingeducation.vente.domain.OffreVendeur;
import com.yowyob.teachingeducation.vente.domain.Paiement;
import com.yowyob.teachingeducation.vente.domain.ResultatPrestataire;
import com.yowyob.teachingeducation.vente.domain.SituationAcheteur;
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

/** Le module vente câblé sur des ports en mémoire, avec une horloge réglable. */
class VenteEnMemoire {

    final HorlogeReglable horloge = new HorlogeReglable(Instant.parse("2027-01-10T09:00:00Z"));
    final HorlogeVente horlogeVente = new HorlogeVente(horloge);
    final VenteProperties proprietes = new VenteProperties(Duration.ofMinutes(15), Duration.ofHours(24),
            Duration.ofMinutes(15), Duration.ofMinutes(2), VenteProperties.ModePaiement.SIMULE, false);

    final FauxCatalogue catalogue = new FauxCatalogue();
    final FauxDevis devis = new FauxDevis();
    final FaussesCommandes commandes = new FaussesCommandes();
    final FauxPaiements paiements = new FauxPaiements();
    final FauxAvoirs avoirs = new FauxAvoirs();
    final FaussesFactures factures = new FaussesFactures();
    final FauxPrestataire prestataire = new FauxPrestataire();
    final FausseBoiteEnvoi evenements = new FausseBoiteEnvoi();
    final TransactionalOperator transaction = transactionSansEffet();
    final ContexteRequete contexte = new ContexteRequete(new FaussesAutorisations());

    final ReglementCommandes reglement = new ReglementCommandes(commandes, paiements, avoirs, factures, catalogue,
            evenements, transaction, horlogeVente);
    final OffreService offres = new OffreService(contexte, catalogue, horlogeVente);
    final AchatService achats = new AchatService(contexte, catalogue, devis, commandes, paiements, avoirs, factures,
            reglement, transaction, proprietes, horlogeVente);
    final PaiementService paiementsService = new PaiementService(contexte, commandes, paiements, prestataire,
            reglement, proprietes, horlogeVente);
    final FausseAnonymisation anonymisation = new FausseAnonymisation(commandes, paiements, devis);
    final CatalogueVenteService suiviCatalogue = new CatalogueVenteService(catalogue, anonymisation);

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
                        c.unites());
                cours.merge(c.coursId(), projete, (ancien, nouveau) -> ancien.version() <= nouveau.version() ? nouveau : ancien);
            });
        }

        @Override
        public Mono<Void> retirerCours(UUID coursId, int version) {
            return Mono.fromRunnable(() -> {
                retraits.merge(coursId, version, Math::max);
                cours.computeIfPresent(coursId, (id, c) -> c.version() <= version
                        ? new CoursVendable(id, c.vendeurId(), c.version(), false, c.unites()) : c);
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
    }

    static final class FauxPaiements implements PaiementRepositoryPort {
        final Map<UUID, Paiement> lignes = new ConcurrentHashMap<>();
        final Map<UUID, Instant> demandes = new ConcurrentHashMap<>();
        final Map<UUID, Instant> verifications = new ConcurrentHashMap<>();

        @Override
        public synchronized Mono<Boolean> reserverDemande(UUID paiementId, Instant maintenant, Instant limite) {
            Paiement p = lignes.get(paiementId);
            Instant actuelle = demandes.get(paiementId);
            if (p == null || p.debitDemandeLe() != null || !p.etat().estEnCours()
                    || (actuelle != null && !actuelle.isBefore(limite))) {
                return Mono.just(false);
            }
            demandes.put(paiementId, maintenant);
            return Mono.just(true);
        }

        @Override
        public Mono<Void> libererDemande(UUID paiementId) {
            return Mono.fromRunnable(() -> demandes.remove(paiementId));
        }

        @Override
        public Mono<Void> marquerDebitDemande(UUID paiementId, Instant le) {
            return Mono.fromRunnable(() -> lignes.computeIfPresent(paiementId, (id, p) -> p.avecDebitDemande(le)));
        }

        @Override
        public Mono<Void> marquerVerifie(UUID paiementId, Instant le) {
            return Mono.fromRunnable(() -> verifications.put(paiementId, le));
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

        @Override
        public synchronized Mono<Boolean> inserer(Paiement p) {
            if (lignes.values().stream().anyMatch(x -> x.cleIdempotence().equals(p.cleIdempotence()))) {
                return Mono.just(false);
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
            return Mono.justOrEmpty(lignes.get(paiementId));
        }

        @Override
        public Mono<Paiement> parCle(String cle) {
            return Mono.justOrEmpty(lignes.values().stream().filter(p -> p.cleIdempotence().equals(cle)).findFirst());
        }

        @Override
        public Mono<Void> enregistrerSession(UUID paiementId, String sessionId) {
            return Mono.fromRunnable(() -> lignes.computeIfPresent(paiementId,
                    (id, p) -> p.sessionId() == null ? p.avecSession(sessionId) : p));
        }

        @Override
        public synchronized Mono<Boolean> changerEtat(Paiement nouveau, Set<EtatPaiement> attendus) {
            Paiement actuel = lignes.get(nouveau.id());
            if (actuel == null || !attendus.contains(actuel.etat())) {
                return Mono.just(false);
            }
            lignes.put(nouveau.id(), new Paiement(actuel.id(), actuel.commandeId(), actuel.acheteurId(),
                    actuel.operateur(), actuel.numero(), actuel.montant(), actuel.devise(), nouveau.etat(),
                    actuel.cleIdempotence(), actuel.sessionId(), actuel.debitDemandeLe(), actuel.creeLe(),
                    nouveau.confirmeLe()));
            return Mono.just(true);
        }

        @Override
        public Flux<Paiement> aRapprocher(Instant avant, int lot) {
            return Flux.fromIterable(lignes.values())
                    .filter(p -> p.etat().estEnCours() && !p.creeLe().isAfter(avant))
                    .sort(Comparator.comparing((Paiement p) -> verifications.getOrDefault(p.id(), Instant.MIN))
                            .thenComparing(Paiement::creeLe))
                    .take(lot);
        }
    }

    static final class FauxAvoirs implements AvoirRepositoryPort {
        final List<MouvementAvoir> mouvements = new CopyOnWriteArrayList<>();

        @Override
        public Mono<Void> verrouiller(String acheteurId) {
            return Mono.empty();
        }

        @Override
        public Mono<Long> solde(String acheteurId) {
            return Mono.just(mouvements.stream().filter(m -> m.acheteurId().equals(acheteurId))
                    .mapToLong(MouvementAvoir::montantSigne).sum());
        }

        @Override
        public synchronized Mono<Boolean> enregistrer(MouvementAvoir m) {
            UUID reference = m.paiementId() != null ? m.paiementId() : m.commandeId();
            boolean existe = mouvements.stream().anyMatch(x -> x.motif() == m.motif()
                    && Objects.equals(x.paiementId() != null ? x.paiementId() : x.commandeId(), reference));
            if (existe) {
                return Mono.just(false);
            }
            mouvements.add(m);
            return Mono.just(true);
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

    /** Prestataire réglable : état rapporté, écart de montant, pannes de chaque appel. */
    static final class FauxPrestataire implements PrestatairePaiementPort {
        volatile EtatPrestataire etat = EtatPrestataire.CONFIRME;
        volatile long ecartMontant;
        volatile boolean enPanne;
        volatile boolean debitEnPanne;
        final AtomicInteger sessions = new AtomicInteger();
        final AtomicInteger demandes = new AtomicInteger();

        @Override
        public Mono<String> creerSession(Paiement paiement, String libelle) {
            if (enPanne) {
                return Mono.error(new IllegalStateException("prestataire injoignable"));
            }
            sessions.incrementAndGet();
            return Mono.just("session-" + paiement.id());
        }

        @Override
        public Mono<Void> demanderDebit(Paiement paiement) {
            if (enPanne || debitEnPanne) {
                return Mono.error(new IllegalStateException("réponse perdue"));
            }
            demandes.incrementAndGet();
            return Mono.empty();
        }

        @Override
        public Mono<ResultatPrestataire> consulter(Paiement paiement) {
            if (enPanne) {
                return Mono.error(new IllegalStateException("prestataire injoignable"));
            }
            return Mono.just(etat == EtatPrestataire.EN_COURS ? ResultatPrestataire.enCours()
                    : new ResultatPrestataire(etat, paiement.montant() + ecartMontant, "XAF", paiement.cleIdempotence()));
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
                    .anyMatch(c -> c.acheteurId().equals(acheteurId) && c.etat() == EtatCommande.EN_ATTENTE)
                    || paiements.lignes.values().stream()
                    .anyMatch(p -> p.acheteurId().equals(acheteurId) && p.etat().estEnCours()));
        }

        @Override
        public Mono<Void> anonymiser(String acheteurId, String alias) {
            return Mono.fromRunnable(() -> {
                commandes.lignes.replaceAll((id, c) -> c.acheteurId().equals(acheteurId)
                        ? new Commande(c.id(), alias, c.devisId(), c.etat(), c.lignes(), c.avoirUtilise(), c.creeLe(),
                                c.expireLe(), c.regleLe())
                        : c);
                paiements.lignes.replaceAll((id, p) -> p.acheteurId().equals(acheteurId)
                        ? new Paiement(p.id(), p.commandeId(), alias, p.operateur(), null, p.montant(), p.devise(),
                                p.etat(), p.cleIdempotence(), p.sessionId(), p.debitDemandeLe(), p.creeLe(),
                                p.confirmeLe())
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
