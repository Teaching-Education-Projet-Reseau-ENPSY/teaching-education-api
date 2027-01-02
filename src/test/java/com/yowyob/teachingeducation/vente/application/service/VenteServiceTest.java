package com.yowyob.teachingeducation.vente.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.yowyob.teachingeducation.shared.web.ErreurApplication;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.vente.VenteProperties;
import com.yowyob.teachingeducation.vente.application.port.in.AcheterUseCase.Article;
import com.yowyob.teachingeducation.vente.application.port.in.AcheterUseCase.CommandePassee;
import com.yowyob.teachingeducation.vente.application.port.in.AcheterUseCase.EtablirDevisCommande;
import com.yowyob.teachingeducation.vente.application.port.in.GererOffreUseCase.FixerOffreCommande;
import com.yowyob.teachingeducation.vente.application.port.in.PayerUseCase.CodeDemande;
import com.yowyob.teachingeducation.vente.application.port.in.PayerUseCase.PayerCommande;
import com.yowyob.teachingeducation.vente.application.port.in.PayerUseCase.SuiviPaiement;
import com.yowyob.teachingeducation.vente.application.service.EvenementsVente.PaiementConfirme;
import com.yowyob.teachingeducation.vente.application.service.EvenementsVente.PaiementRembourse;
import com.yowyob.teachingeducation.vente.application.service.EvenementsVente.SequestreLibere;
import com.yowyob.teachingeducation.vente.application.service.VenteEnMemoire.KernelSimule.Scenario;
import com.yowyob.teachingeducation.vente.domain.Commande;
import com.yowyob.teachingeducation.vente.domain.CoursVendable;
import com.yowyob.teachingeducation.vente.domain.DevisAchat;
import com.yowyob.teachingeducation.vente.domain.EtatCommande;
import com.yowyob.teachingeducation.vente.domain.EtatPaiement;
import com.yowyob.teachingeducation.vente.domain.ModeVente;
import com.yowyob.teachingeducation.vente.domain.Paiement;
import com.yowyob.teachingeducation.vente.domain.Sequestre;
import com.yowyob.teachingeducation.vente.domain.UniteTarifee;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.mockito.Mockito;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

/**
 * Parcours d'achat complet sur des ports en mémoire et un Kernel simulé : CU35, CU28, CU29, CU30 et
 * le paiement par séquestre (docs/kernel/sequestre.md). Les cas demandés par M1 y sont : parts
 * arrondies, double clic, réponse perdue puis relecture, refus du code, solde insuffisant, plantage
 * après mise en séquestre puis rattrapage, deux commandes de la même unité et remboursement,
 * libération envoyée deux fois. Transactions et SQL : VenteIntegrationTest.
 */
class VenteServiceTest {

    private static final String VENDEUR = "vendeur-1";
    private static final String AWA = "awa";
    private static final String BOB = "bob";
    private static final String ADMIN = "admin-1";
    private static final String CODE = "482913";

    private VenteEnMemoire vente;
    private final UUID cours = UUID.randomUUID();
    private final UUID a = UUID.randomUUID();
    private final UUID b = UUID.randomUUID();
    private final UUID c = UUID.randomUUID();
    private final UUID d = UUID.randomUUID();
    private final UUID e = UUID.randomUUID();
    private final UUID f = UUID.randomUUID();

    @BeforeEach
    void publierLeCoursDuModele() {
        vente = new VenteEnMemoire();
        // § 2.6 : A et B à 8 000, C à F à 1 000, cours complet à 11 000.
        vente.suiviCatalogue.coursPublie(new CoursVendable(cours, VENDEUR, 1, true, Set.of(a, b, c, d, e, f))).block();
        en(VENDEUR, vente.offres.fixer(cours, offreDuModele(ModeVente.MIXTE))).block();
    }

    private FixerOffreCommande offreDuModele(ModeVente mode) {
        return new FixerOffreCommande(11_000, List.of(
                new UniteTarifee(a, 8_000), new UniteTarifee(b, 8_000), new UniteTarifee(c, 1_000),
                new UniteTarifee(d, 1_000), new UniteTarifee(e, 1_000), new UniteTarifee(f, 1_000)), mode, Set.of());
    }

    // ------------------------------------------------------------------ outils

    private static <T> Mono<T> en(String utilisateur, Mono<T> appel) {
        Jwt jwt = Jwt.withTokenValue("jeton-" + utilisateur).header("alg", "none").subject(utilisateur)
                .claim("preferredUsername", utilisateur).claim("organizationId", "org-" + utilisateur).build();
        return appel.contextWrite(ReactiveSecurityContextHolder.withAuthentication(new JwtAuthenticationToken(jwt, List.of())));
    }

    private static void erreur(Mono<?> appel, int statut, String code) {
        StepVerifier.create(appel).expectErrorSatisfies(x -> {
            assertThat(x).isInstanceOf(ErreurApplication.class);
            assertThat(((ErreurApplication) x).statut().value()).isEqualTo(statut);
            assertThat(((ErreurApplication) x).code()).isEqualTo(code);
        }).verify();
    }

    private DevisAchat devis(String qui, Article... articles) {
        return en(qui, vente.achats.etablirDevis(new EtablirDevisCommande(List.of(articles)))).block();
    }

    private Article unites(UUID... ids) {
        return new Article(cours, Set.of(ids), false);
    }

    private Commande commander(String qui, Article... articles) {
        return en(qui, vente.achats.passerCommande(devis(qui, articles).id())).block().commande();
    }

    private CodeDemande demanderCode(String qui, Commande commande) {
        return en(qui, vente.paiementsService.demanderCode(commande.id())).block();
    }

    private Mono<SuiviPaiement> payerAvecCode(String qui, Commande commande) {
        CodeDemande code = demanderCode(qui, commande);
        return en(qui, vente.paiementsService.payer(commande.id(), new PayerCommande(code.defi().jeton(), CODE)));
    }

    private SuiviPaiement payer(String qui, Commande commande) {
        return payerAvecCode(qui, commande).block();
    }

    private Commande acheter(String qui, Article... articles) {
        return payer(qui, commander(qui, articles)).commande();
    }

    private Paiement paiementDe(Commande commande) {
        return vente.paiements.parCommande(commande.id()).block();
    }

    private EtatCommande etat(Commande commande) {
        return vente.commandes.lignes.get(commande.id()).etat();
    }

    /** Plantage simulé : code soumis et argent mis en séquestre, mais notre API tombe avant d'enregistrer. */
    private Paiement plantageApresMiseEnSequestre(Commande commande) {
        demanderCode(AWA, commande);
        Paiement enCours = vente.reglement.soumettre(commande, paiementDe(commande)).block();
        vente.kernel.tenir(enCours);
        return enCours;
    }

    private void expirerTout() {
        vente.horloge.avancer(Duration.ofHours(25));
        vente.paiementsService.expirerCommandes().block();
    }

    // ------------------------------------------------------------------ offre (CU35)

    @Test
    void seulLeVendeurFixeLesPrix() {
        erreur(en(BOB, vente.offres.fixer(cours, offreDuModele(ModeVente.MIXTE))), 403, "ACCES_REFUSE");
    }

    @Test
    void uneOffreInvalideEstRefuseeAvecSonCode() {
        erreur(en(VENDEUR, vente.offres.fixer(cours, new FixerOffreCommande(5_000, List.of(
                new UniteTarifee(a, 8_000), new UniteTarifee(b, 8_000), new UniteTarifee(c, 1_000),
                new UniteTarifee(d, 1_000), new UniteTarifee(e, 1_000), new UniteTarifee(f, 1_000)),
                ModeVente.MIXTE, Set.of()))), 422, "PRIX_COMPLET_TROP_BAS");
    }

    @Test
    void lOffrePubliqueEstEnVente() {
        var offre = vente.offres.consulter(cours).block();
        assertThat(offre.enVente()).isTrue();
        assertThat(offre.offre().version()).isEqualTo(1);
    }

    @Test
    void unCoursVenduEnEntierRefuseUneUniteSeule() {
        en(VENDEUR, vente.offres.fixer(cours, offreDuModele(ModeVente.COMPLET))).block();

        erreur(en(AWA, vente.achats.etablirDevis(new EtablirDevisCommande(List.of(unites(a))))), 422,
                "MODE_VENTE_COMPLET");
        assertThat(devis(AWA, new Article(cours, Set.of(), true)).total()).isEqualTo(11_000);
    }

    // ------------------------------------------------------------------ devis (CU28, CU29)

    @Test
    void leDevisAppliqueLaTarificationDegressive() {
        acheter(AWA, unites(a));

        DevisAchat devis = devis(AWA, unites(b));

        assertThat(devis.total()).isEqualTo(2_240);
        assertThat(devis.expireLe()).isEqualTo(vente.horloge.instant().plus(Duration.ofMinutes(15)));
    }

    @Test
    void leCoursCompletEstProposeA90PourCentDuComplement() {
        acheter(AWA, unites(a));

        DevisAchat devis = devis(AWA, unites(b, c, d, e));

        assertThat(devis.total()).isEqualTo(2_878);
        assertThat(devis.lignes().get(0).complement()).isEqualTo(3_000);
        assertThat(devis.lignes().get(0).proposerCoursComplet()).isTrue();
    }

    @Test
    void lePassageAuCoursCompletCouteLeComplement() {
        acheter(AWA, unites(a));

        DevisAchat devis = devis(AWA, new Article(cours, Set.of(), true));

        assertThat(devis.total()).isEqualTo(3_000);
        assertThat(devis.lignes().get(0).uniteIds()).containsExactlyInAnyOrder(b, c, d, e, f);
    }

    @Test
    void unArticleDejaPossedeEstRefuse() {
        acheter(AWA, unites(a));
        erreur(en(AWA, vente.achats.etablirDevis(new EtablirDevisCommande(List.of(unites(a, b))))), 422,
                "ARTICLE_DEJA_POSSEDE");
    }

    @Test
    void leVendeurNAchetePasSonPropreCours() {
        erreur(en(VENDEUR, vente.achats.etablirDevis(new EtablirDevisCommande(List.of(unites(a))))), 422,
                "PROPRE_COURS");
    }

    @Test
    void unCoursRetireNEstPlusVendu() {
        vente.suiviCatalogue.coursRetire(cours, 1).block();
        erreur(en(AWA, vente.achats.etablirDevis(new EtablirDevisCommande(List.of(unites(a))))), 422,
                "COURS_NON_DISPONIBLE");
    }

    @Test
    void unRetraitRecuAvantLaPublicationLEmporte() {
        // Point 15 de la revue.
        UUID autre = UUID.randomUUID();
        vente.suiviCatalogue.coursRetire(autre, 1).block();
        vente.suiviCatalogue.coursPublie(new CoursVendable(autre, VENDEUR, 1, true, Set.of(UUID.randomUUID()))).block();

        assertThat(vente.catalogue.cours.get(autre).publie()).isFalse();
        // Une version plus récente, publiée ensuite, est bien en vente.
        vente.suiviCatalogue.coursPublie(new CoursVendable(autre, VENDEUR, 2, true, Set.of(UUID.randomUUID()))).block();
        assertThat(vente.catalogue.cours.get(autre).publie()).isTrue();
    }

    // ------------------------------------------------------------------ commande (CU28 étape 3)

    @Test
    void validerDeuxFoisLeMemeDevisRendLaMemeCommande() {
        DevisAchat devis = devis(AWA, unites(a));

        CommandePassee premiere = en(AWA, vente.achats.passerCommande(devis.id())).block();
        CommandePassee seconde = en(AWA, vente.achats.passerCommande(devis.id())).block();

        assertThat(premiere.creee()).isTrue();
        assertThat(seconde.creee()).isFalse();
        assertThat(seconde.commande().id()).isEqualTo(premiere.commande().id());
        assertThat(vente.commandes.lignes).hasSize(1);
    }

    @Test
    void unPrixGarantiExpireImposeUnNouveauDevis() {
        DevisAchat devis = devis(AWA, unites(a));
        vente.horloge.avancer(Duration.ofMinutes(16));

        erreur(en(AWA, vente.achats.passerCommande(devis.id())), 409, "PRIX_GARANTI_EXPIRE");
    }

    @Test
    void unAchatEntreLeDevisEtLaCommandeImposeUnNouveauDevis() {
        DevisAchat ancien = devis(AWA, unites(b));
        acheter(AWA, unites(a));

        erreur(en(AWA, vente.achats.passerCommande(ancien.id())), 409, "DROITS_MODIFIES");
    }

    @Test
    void uneSeuleCommandeEnAttenteParCours() {
        // Point 5 de la revue : six commandes d'une unité créées avant d'en payer une coûtaient 20 000.
        DevisAchat[] devis = {devis(AWA, unites(a)), devis(AWA, unites(b)), devis(AWA, unites(c)),
            devis(AWA, unites(d)), devis(AWA, unites(e)), devis(AWA, unites(f))};
        Commande premiere = en(AWA, vente.achats.passerCommande(devis[0].id())).block().commande();

        for (int i = 1; i < devis.length; i++) {
            erreur(en(AWA, vente.achats.passerCommande(devis[i].id())), 409, "COMMANDE_EN_COURS");
        }
        assertThat(vente.commandes.lignes).hasSize(1);

        // Une fois la première payée, la suivante est recalculée avec la remise.
        payer(AWA, premiere);
        erreur(en(AWA, vente.achats.passerCommande(devis[1].id())), 409, "DROITS_MODIFIES");
        assertThat(devis(AWA, unites(b)).total()).isEqualTo(2_240);
    }

    @Test
    void lesCommandesDUnAutreSontIntrouvables() {
        Commande commande = commander(AWA, unites(a));

        erreur(en(BOB, vente.achats.consulterCommande(commande.id())), 404, "RESSOURCE_INTROUVABLE");
        erreur(en(BOB, vente.paiementsService.demanderCode(commande.id())), 404, "RESSOURCE_INTROUVABLE");
        erreur(en(BOB, vente.paiementsService.payer(commande.id(), new PayerCommande("defi", CODE))), 404,
                "RESSOURCE_INTROUVABLE");
    }

    // ------------------------------------------------------------------ vendeur et portefeuilles

    @Test
    void lOrganisationDeLaSessionDuFormateurEstRetenueAuPremierPrix() {
        assertThat(vente.vendeurs.comptes.get(VENDEUR).organisationId()).isEqualTo("org-" + VENDEUR);
        assertThat(vente.vendeurs.comptes.get(VENDEUR).portefeuilleId()).isEqualTo("w-org-" + VENDEUR);
        assertThat(en(VENDEUR, vente.vendeursService.monCompte()).block().organisationId()).isEqualTo("org-" + VENDEUR);
    }

    @Test
    void unVendeurSansPortefeuilleNeFixePasDOffre() {
        UUID autre = UUID.randomUUID();
        vente.kernel.organisationsSansPortefeuille.add("org-vendeur-2");
        vente.suiviCatalogue.coursPublie(new CoursVendable(autre, "vendeur-2", 1, true, Set.of(UUID.randomUUID())))
                .block();

        erreur(en("vendeur-2", vente.offres.fixer(autre, new FixerOffreCommande(1_000,
                List.of(new UniteTarifee(vente.catalogue.cours.get(autre).unites().iterator().next(), 1_000)),
                ModeVente.MIXTE, Set.of()))), 422, "VENDEUR_SANS_PORTEFEUILLE");
        assertThat(vente.vendeurs.comptes.containsKey("vendeur-2")).isFalse();
        assertThat(vente.vendeursService.peutVendre("vendeur-2").block()).isFalse();
        assertThat(vente.vendeursService.peutVendre(VENDEUR).block()).isTrue();
    }

    @Test
    void lOrganisationDUneInstitutionNEstPasRetenuePourUnIndependant() {
        UUID autre = UUID.randomUUID();
        UUID unite = UUID.randomUUID();
        vente.organisations.parInstitution.put(UUID.randomUUID(), "org-vendeur-3");
        vente.suiviCatalogue.coursPublie(new CoursVendable(autre, "vendeur-3", 1, true, Set.of(unite))).block();

        erreur(en("vendeur-3", vente.offres.fixer(autre, new FixerOffreCommande(1_000,
                List.of(new UniteTarifee(unite, 1_000)), ModeVente.MIXTE, Set.of()))), 422, "ORGANISATION_D_INSTITUTION");
    }

    @Test
    void unCoursDInstitutionEstEncaisseParLOrganisationDeLInstitution() {
        UUID institution = UUID.randomUUID();
        UUID coursCampus = UUID.randomUUID();
        UUID unite = UUID.randomUUID();
        vente.suiviCatalogue.coursPublie(new CoursVendable(coursCampus, "prof-1", 1, true, Set.of(unite), institution))
                .block();
        FixerOffreCommande prix = new FixerOffreCommande(1_000, List.of(new UniteTarifee(unite, 1_000)),
                ModeVente.MIXTE, Set.of());

        // Organisation de l'institution pas encore lisible (port de M3) : pas de vente.
        erreur(en("prof-1", vente.offres.fixer(coursCampus, prix)), 422, "VENDEUR_SANS_PORTEFEUILLE");
        assertThat(vente.vendeursService.peutVendre("prof-1", institution).block()).isFalse();

        vente.organisations.parInstitution.put(institution, "org-institution");
        en("prof-1", vente.offres.fixer(coursCampus, prix)).block();
        Commande commande = commander(AWA, new Article(coursCampus, Set.of(unite), false));
        payer(AWA, commande);

        SequestreLibere libere = (SequestreLibere) vente.evenements.deType(EvenementsVente.SEQUESTRE_LIBERE).get(0)
                .charge();
        assertThat(libere.vendeurId()).isEqualTo("org-institution");
        assertThat(vente.vendeurs.comptes.containsKey("prof-1")).isFalse();
        assertThat(vente.vendeursService.peutVendre("prof-1", institution).block()).isTrue();
    }

    @Test
    void unVendeurQuiPerdSonPortefeuilleNeRecoitPlusDePaiement() {
        Commande commande = commander(AWA, unites(a));
        vente.kernel.organisationsSansPortefeuille.add("org-" + VENDEUR);

        erreur(en(AWA, vente.paiementsService.demanderCode(commande.id())), 422, "VENDEUR_SANS_PORTEFEUILLE");
    }

    @Test
    void sansPortefeuilleDePlateformeNiCompteDeServiceLaVenteEstDesactivee() {
        Commande commande = commander(AWA, unites(a));
        PaiementService kernelIncomplet = vente.paiementService(VenteEnMemoire.proprietes(
                VenteProperties.ModePaiement.KERNEL));

        erreur(en(AWA, kernelIncomplet.demanderCode(commande.id())), 503, "VENTE_DESACTIVEE");
        erreur(en(AWA, kernelIncomplet.payer(commande.id(), new PayerCommande("defi", CODE))), 503, "VENTE_DESACTIVEE");
        assertThat(vente.kernel.demandesDeCode).isEmpty();
        assertThat(vente.paiements.lignes).isEmpty();
    }

    @Test
    void unPanierDePlusieursVendeursEstRefuse() {
        UUID autre = UUID.randomUUID();
        UUID unite = UUID.randomUUID();
        vente.suiviCatalogue.coursPublie(new CoursVendable(autre, "vendeur-2", 1, true, Set.of(unite))).block();
        en("vendeur-2", vente.offres.fixer(autre, new FixerOffreCommande(1_000, List.of(new UniteTarifee(unite, 1_000)),
                ModeVente.MIXTE, Set.of()))).block();

        erreur(en(AWA, vente.achats.etablirDevis(new EtablirDevisCommande(List.of(unites(a),
                new Article(autre, Set.of(unite), false))))), 422, "PANIER_PLUSIEURS_VENDEURS");
    }

    // ------------------------------------------------------------------ paiement par séquestre

    @Test
    void unSequestreTenuConfirmeLaCommandePuisEstLibereAussitot() {
        Commande commande = commander(AWA, unites(a, b));

        SuiviPaiement suivi = payer(AWA, commande);

        assertThat(suivi.commande().etat()).isEqualTo(EtatCommande.PAYEE);
        assertThat(suivi.paiement().etat()).isEqualTo(EtatPaiement.LIBERE);
        assertThat(vente.commandes.reservations).isEmpty();
        assertThat(vente.kernel.creations.get()).isEqualTo(1);
        assertThat(vente.kernel.liberations.get()).isEqualTo(1);
        assertThat(en(AWA, vente.achats.facture(commande.id())).block().montantPaye()).isEqualTo(10_240);
        assertThat(en(AWA, vente.achats.facture(commande.id())).block().numero()).isEqualTo("FV-2027-000001");

        List<?> confirmations = vente.evenements.deType(EvenementsVente.PAIEMENT_CONFIRME);
        assertThat(confirmations).hasSize(1);
        PaiementConfirme confirme = (PaiementConfirme) vente.evenements.deType(EvenementsVente.PAIEMENT_CONFIRME).get(0)
                .charge();
        assertThat(confirme.montantXaf()).isEqualTo(10_240);
        assertThat(confirme.avoirUtiliseXaf()).isZero();
        assertThat(confirme.operateur()).isEqualTo("PORTEFEUILLE");
        assertThat(confirme.sequestreId()).isEqualTo(suivi.paiement().sequestreId());
        assertThat(confirme.sousCommandes().get(0).unites()).containsExactlyInAnyOrder(a, b);

        SequestreLibere libere = (SequestreLibere) vente.evenements.deType(EvenementsVente.SEQUESTRE_LIBERE).get(0)
                .charge();
        assertThat(libere.vendeurId()).isEqualTo("org-" + VENDEUR);
        assertThat(libere.montantXaf()).isEqualTo(10_240);
        assertThat(libere.partPlateformeXaf()).isEqualTo(512);
        assertThat(libere.partVendeurXaf()).isEqualTo(9_728);
        assertThat(vente.evenements.deType("vente.paiement.converti_en_avoir")).isEmpty();
    }

    @Test
    void unPassageGratuitAuCoursCompletEstPayeSansSequestreNiCode() {
        // Toutes les unités achetées (valeur plafonnée au prix du cours complet), puis le vendeur ajoute une
        // unité G : le passage au cours complet ne coûte plus rien (règle 2.6), calculé par le serveur.
        acheter(AWA, unites(a, b, c, d, e, f));
        UUID g = UUID.randomUUID();
        vente.suiviCatalogue.coursPublie(new CoursVendable(cours, VENDEUR, 2, true, Set.of(a, b, c, d, e, f, g)))
                .block();
        en(VENDEUR, vente.offres.fixer(cours, new FixerOffreCommande(11_000, List.of(
                new UniteTarifee(a, 8_000), new UniteTarifee(b, 8_000), new UniteTarifee(c, 1_000),
                new UniteTarifee(d, 1_000), new UniteTarifee(e, 1_000), new UniteTarifee(f, 1_000),
                new UniteTarifee(g, 1_000)), ModeVente.MIXTE, Set.of()))).block();
        vente.evenements.publies.clear();
        int creations = vente.kernel.creations.get();

        Commande gratuite = commander(AWA, new Article(cours, Set.of(), true));

        assertThat(gratuite.montantAPayer()).isZero();
        assertThat(gratuite.etat()).isEqualTo(EtatCommande.PAYEE);
        assertThat(vente.kernel.creations.get()).isEqualTo(creations);
        Paiement trace = paiementDe(gratuite);
        assertThat(trace.etat()).isEqualTo(EtatPaiement.LIBERE);
        assertThat(trace.montant()).isZero();
        assertThat(trace.sequestreId()).isNull();
        assertThat(en(AWA, vente.achats.facture(gratuite.id())).block().montantPaye()).isZero();
        PaiementConfirme confirme = (PaiementConfirme) vente.evenements.deType(EvenementsVente.PAIEMENT_CONFIRME)
                .get(0).charge();
        assertThat(confirme.montantXaf()).isZero();
        assertThat(confirme.sequestreId()).isNull();
        assertThat(confirme.sousCommandes().get(0).lignes().get(0).coursComplet()).isTrue();
        assertThat(vente.evenements.deType(EvenementsVente.SEQUESTRE_LIBERE)).isEmpty();
        erreur(en(AWA, vente.paiementsService.demanderCode(gratuite.id())), 409, "COMMANDE_NON_PAYABLE");
    }

    @Test
    void lesPartsSontArrondiesALUniteEtFigeesALaDemandeDuCode() {
        // 1 000 × 3,75 % = 37,5 → 38 pour la plateforme, 962 pour le vendeur.
        Mockito.when(vente.parametres.commissionPourcent(ArgumentMatchers.any()))
                .thenReturn(Mono.just(new BigDecimal("3.75")));
        Commande commande = commander(AWA, unites(c));
        CodeDemande code = demanderCode(AWA, commande);
        // La commission change entre la demande du code et le paiement : les parts restent figées.
        Mockito.when(vente.parametres.commissionPourcent(ArgumentMatchers.any()))
                .thenReturn(Mono.just(new BigDecimal("50")));

        Paiement paye = en(AWA, vente.paiementsService.payer(commande.id(), new PayerCommande(code.defi().jeton(), CODE)))
                .block().paiement();

        assertThat(code.paiement().parts().partPlateforme()).isEqualTo(38);
        assertThat(code.paiement().parts().taux()).isEqualTo(new BigDecimal("0.0375"));
        assertThat(code.paiement().parts().partVendeur()).isEqualTo(962);
        assertThat(vente.kernel.demandesDeCode.get(0).get("plateforme")).isEqualTo(38L);
        assertThat(vente.kernel.demandesDeCode.get(0).get("portefeuilleVendeur")).isEqualTo("w-org-" + VENDEUR);
        assertThat(paye.parts().partPlateforme()).isEqualTo(38);
        SequestreLibere libere = (SequestreLibere) vente.evenements.deType(EvenementsVente.SEQUESTRE_LIBERE).get(0)
                .charge();
        assertThat(libere.partPlateformeXaf() + libere.partVendeurXaf()).isEqualTo(libere.montantXaf());
    }

    @Test
    void unDoubleClicNeSoumetQuUneTentative() {
        Commande commande = commander(AWA, unites(a));
        CodeDemande code = demanderCode(AWA, commande);
        // Le premier clic a soumis la tentative (commande PAIEMENT_EN_COURS) et attend le Kernel.
        vente.reglement.soumettre(commande, code.paiement()).block();

        erreur(en(AWA, vente.paiementsService.payer(commande.id(), new PayerCommande(code.defi().jeton(), CODE))), 409,
                "PAIEMENT_DEJA_EN_COURS");
        erreur(en(AWA, vente.paiementsService.demanderCode(commande.id())), 409, "COMMANDE_NON_PAYABLE");
        assertThat(vente.kernel.creations.get()).isZero();
    }

    @Test
    void unPaiementDejaPayeNEstPasRejoue() {
        Commande commande = commander(AWA, unites(a));
        CodeDemande code = demanderCode(AWA, commande);
        en(AWA, vente.paiementsService.payer(commande.id(), new PayerCommande(code.defi().jeton(), CODE))).block();

        erreur(en(AWA, vente.paiementsService.payer(commande.id(), new PayerCommande(code.defi().jeton(), CODE))), 409,
                "COMMANDE_NON_PAYABLE");
        assertThat(vente.kernel.creations.get()).isEqualTo(1);
        assertThat(vente.evenements.deType(EvenementsVente.PAIEMENT_CONFIRME)).hasSize(1);
    }

    @Test
    void uneReponsePerdueEstRelueEtJamaisRejouee() {
        vente.kernel.scenario = Scenario.REPONSE_PERDUE;
        Commande commande = commander(AWA, unites(a));

        SuiviPaiement suivi = payer(AWA, commande);

        assertThat(vente.kernel.creations.get()).isEqualTo(1);
        assertThat(suivi.paiement().etat()).isEqualTo(EtatPaiement.LIBERE);
        assertThat(suivi.commande().etat()).isEqualTo(EtatCommande.PAYEE);
        assertThat(vente.evenements.deType(EvenementsVente.PAIEMENT_CONFIRME)).hasSize(1);
    }

    @Test
    void uneErreurIncertaineNAbandonnePasLePaiementAvantLeRattrapage() {
        vente.kernel.scenario = Scenario.PANNE_AVANT;
        Commande commande = commander(AWA, unites(a));

        // Délai dépassé sans séquestre relu : on ne sait pas, le paiement reste en cours.
        erreur(payerAvecCode(AWA, commande), 409, "PAIEMENT_A_VERIFIER");
        assertThat(etat(commande)).isEqualTo(EtatCommande.PAIEMENT_EN_COURS);
        assertThat(paiementDe(commande).etat()).isEqualTo(EtatPaiement.EN_COURS);
        erreur(en(AWA, vente.paiementsService.demanderCode(commande.id())), 409, "COMMANDE_NON_PAYABLE");

        // Après le délai (2 min), le rattrapage relit : toujours aucun séquestre, la tentative est abandonnée.
        vente.horloge.avancer(Duration.ofMinutes(3));
        vente.paiementsService.rattraper().block();
        assertThat(etat(commande)).isEqualTo(EtatCommande.EN_ATTENTE);
        assertThat(paiementDe(commande).etat()).isEqualTo(EtatPaiement.ABANDONNE);
        assertThat(paiementDe(commande).motif()).isEqualTo(Paiement.AUCUN_SEQUESTRE);

        vente.kernel.scenario = Scenario.TENU;
        Paiement paye = payer(AWA, commande).paiement();

        assertThat(vente.kernel.creations.get()).isEqualTo(2);
        assertThat(paye.etat()).isEqualTo(EtatPaiement.LIBERE);
        assertThat(paye.id()).isEqualTo(paiementDe(commande).id());
    }

    @Test
    void unCodeRefuseNeBloqueRienEtLaCommandeRestePayable() {
        vente.kernel.scenario = Scenario.CODE_REFUSE;
        Commande commande = commander(AWA, unites(a));

        erreur(payerAvecCode(AWA, commande), 422, "CODE_REFUSE");

        assertThat(etat(commande)).isEqualTo(EtatCommande.EN_ATTENTE);
        assertThat(paiementDe(commande).etat()).isEqualTo(EtatPaiement.ABANDONNE);
        assertThat(vente.evenements.publies).isEmpty();
        // Sans nouveau code, la tentative abandonnée ne peut pas être resoumise.
        erreur(en(AWA, vente.paiementsService.payer(commande.id(), new PayerCommande("defi-1", CODE))), 409,
                "CODE_NON_DEMANDE");
        vente.kernel.scenario = Scenario.TENU;
        assertThat(payer(AWA, commande).commande().etat()).isEqualTo(EtatCommande.PAYEE);
    }

    @Test
    void unSoldeInsuffisantRenvoieVersLaRecharge() {
        vente.kernel.scenario = Scenario.SOLDE_INSUFFISANT;
        Commande commande = commander(AWA, unites(a));

        erreur(payerAvecCode(AWA, commande), 422, "SOLDE_INSUFFISANT");

        assertThat(etat(commande)).isEqualTo(EtatCommande.EN_ATTENTE);
        assertThat(paiementDe(commande).motif()).isEqualTo(Paiement.SOLDE_INSUFFISANT);
        assertThat(vente.evenements.publies).isEmpty();
    }

    @Test
    void uneRelectureImpossibleLaisseLeRattrapageTrancher() {
        vente.kernel.scenario = Scenario.PANNE_AVANT;
        vente.kernel.relectureEnPanneApresCreation = true;
        Commande commande = commander(AWA, unites(a));

        erreur(payerAvecCode(AWA, commande), 409, "PAIEMENT_A_VERIFIER");
        assertThat(paiementDe(commande).etat()).isEqualTo(EtatPaiement.EN_COURS);
        assertThat(etat(commande)).isEqualTo(EtatCommande.PAIEMENT_EN_COURS);

        // Trop tôt (moins de 2 min) : rien n'est relu.
        vente.kernel.relectureEnPanneApresCreation = false;
        vente.horloge.avancer(Duration.ofMinutes(1));
        assertThat(vente.paiementsService.rattraper().block()).isZero();

        vente.horloge.avancer(Duration.ofMinutes(2));
        vente.paiementsService.rattraper().block();

        assertThat(paiementDe(commande).etat()).isEqualTo(EtatPaiement.ABANDONNE);
        assertThat(etat(commande)).isEqualTo(EtatCommande.EN_ATTENTE);
        assertThat(vente.kernel.creations.get()).isEqualTo(1);
    }

    @Test
    void unRefusNonReconnuDonneUnEchecGeneriqueSansNouvelEssai() {
        vente.kernel.scenario = Scenario.REFUS_INCONNU;
        Commande commande = commander(AWA, unites(a));

        erreur(payerAvecCode(AWA, commande), 422, "PAIEMENT_REFUSE");

        assertThat(vente.kernel.creations.get()).isEqualTo(1);
        assertThat(etat(commande)).isEqualTo(EtatCommande.EN_ATTENTE);
    }

    @Test
    void unEtatDeSequestreInconnuNEstNiLibereNiRembourseNiAbandonne() {
        vente.kernel.scenario = Scenario.REPONSE_PERDUE_ETAT_INCONNU;
        Commande commande = commander(AWA, unites(a));

        erreur(payerAvecCode(AWA, commande), 409, "PAIEMENT_A_VERIFIER");
        vente.horloge.avancer(Duration.ofMinutes(6));
        vente.paiementsService.rattraper().block();
        vente.paiementsService.rattraper().block();

        assertThat(paiementDe(commande).etat()).isEqualTo(EtatPaiement.EN_COURS);
        assertThat(etat(commande)).isEqualTo(EtatCommande.PAIEMENT_EN_COURS);
        assertThat(vente.kernel.creations.get()).isEqualTo(1);
        assertThat(vente.kernel.liberations.get()).isZero();
        assertThat(vente.kernel.remboursements.get()).isZero();
        assertThat(vente.evenements.publies).isEmpty();
        // Une nouvelle demande de code ne relance pas de séquestre.
        erreur(en(AWA, vente.paiementsService.demanderCode(commande.id())), 409, "COMMANDE_NON_PAYABLE");
    }

    @Test
    void unPaiementEnCoursSurUneCommandeExpireeEstRattrape() {
        vente.kernel.scenario = Scenario.REPONSE_PERDUE_ETAT_INCONNU;
        Commande commande = commander(AWA, unites(a));
        erreur(payerAvecCode(AWA, commande), 409, "PAIEMENT_A_VERIFIER");

        vente.horloge.avancer(Duration.ofHours(25));
        vente.paiementsService.expirerCommandes().block();
        int relectures = vente.kernel.relectures.get();
        vente.paiementsService.rattraper().block();
        // Relu même après l'expiration ; état encore inconnu : rien n'est décidé.
        assertThat(vente.kernel.relectures.get()).isEqualTo(relectures + 1);
        assertThat(paiementDe(commande).etat()).isEqualTo(EtatPaiement.EN_COURS);

        // Yowyob finit par montrer le séquestre tenu : le rattrapage honore la vente.
        var s = vente.kernel.parCommande.get(commande.id());
        vente.kernel.parCommande.put(commande.id(), new Sequestre(s.id(), Sequestre.Statut.TENU, s.montant()));
        vente.paiementsService.rattraper().block();

        assertThat(paiementDe(commande).etat()).isEqualTo(EtatPaiement.LIBERE);
        assertThat(etat(commande)).isEqualTo(EtatCommande.PAYEE);
        assertThat(vente.kernel.creations.get()).isEqualTo(1);
        assertThat(vente.evenements.deType(EvenementsVente.PAIEMENT_CONFIRME)).hasSize(1);
    }

    @Test
    void unPaiementEnCoursSansSequestreSurUneCommandeExpireeEstAbandonnePuisExpire() {
        vente.kernel.scenario = Scenario.PANNE_AVANT;
        Commande commande = commander(AWA, unites(a));
        erreur(payerAvecCode(AWA, commande), 409, "PAIEMENT_A_VERIFIER");

        vente.horloge.avancer(Duration.ofHours(25));
        vente.paiementsService.rattraper().block();
        vente.paiementsService.expirerCommandes().block();

        assertThat(paiementDe(commande).etat()).isEqualTo(EtatPaiement.ABANDONNE);
        assertThat(etat(commande)).isEqualTo(EtatCommande.EXPIREE);
    }

    @Test
    void unSequestreAuxPartsDiscordantesNEstJamaisTenuEtEstRembourse() {
        vente.kernel.decalagePartVendeur = 50;
        Commande commande = commander(AWA, unites(a));

        SuiviPaiement suivi = payer(AWA, commande);

        assertThat(suivi.paiement().etat()).isEqualTo(EtatPaiement.REMBOURSE);
        assertThat(suivi.paiement().motif()).isEqualTo(Paiement.PANNE);
        assertThat(suivi.paiement().tenuLe()).isNull();
        assertThat(suivi.commande().etat()).isEqualTo(EtatCommande.EN_ATTENTE);
        assertThat(vente.kernel.remboursements.get()).isEqualTo(1);
        assertThat(vente.kernel.liberations.get()).isZero();
        // Aucun droit n'a été créé : ni confirmation, ni révocation.
        assertThat(vente.evenements.publies).isEmpty();

        // La commande redevient payable avec un nouveau code (un nouveau séquestre au nom de la commande).
        vente.kernel.decalagePartVendeur = 0;
        vente.kernel.parCommande.remove(commande.id());
        assertThat(payer(AWA, commande).paiement().etat()).isEqualTo(EtatPaiement.LIBERE);
        assertThat(etat(commande)).isEqualTo(EtatCommande.PAYEE);
    }

    @Test
    void unSequestreTrouveApresLAbandonEstRembourse() {
        vente.kernel.scenario = Scenario.CODE_REFUSE;
        Commande commande = commander(AWA, unites(a));
        erreur(payerAvecCode(AWA, commande), 422, "CODE_REFUSE");
        Paiement abandonne = paiementDe(commande);

        // Le Kernel montre pourtant un séquestre pour la commande, vu par une voie restée sur EN_COURS.
        Paiement perime = new Paiement(abandonne.id(), abandonne.commandeId(), abandonne.acheteurId(),
                abandonne.vendeurId(), abandonne.organisationVendeur(), abandonne.parts(), abandonne.portefeuilles(),
                EtatPaiement.EN_COURS, null, null, abandonne.creeLe(), abandonne.creeLe(), null, null, null);
        Sequestre egare = vente.kernel.tenir(perime);
        Paiement aRendre = vente.reglement.tenir(perime, egare).block();
        vente.paiementsService.mener(aRendre).block();

        assertThat(paiementDe(commande).etat()).isEqualTo(EtatPaiement.REMBOURSE);
        assertThat(paiementDe(commande).motif()).isEqualTo(Paiement.PANNE);
        assertThat(etat(commande)).isEqualTo(EtatCommande.EN_ATTENTE);
        assertThat(vente.evenements.publies).isEmpty();
    }

    @Test
    void unSequestreDejaPresentEstReprisAuLieuDEtreDouble() {
        Commande commande = commander(AWA, unites(a));
        CodeDemande code = demanderCode(AWA, commande);
        // Un séquestre existe déjà pour la commande (tentative précédente dont la trace s'est perdue).
        vente.kernel.tenir(code.paiement());

        Paiement paye = en(AWA, vente.paiementsService.payer(commande.id(), new PayerCommande(code.defi().jeton(), CODE)))
                .block().paiement();

        assertThat(vente.kernel.creations.get()).isZero();
        assertThat(paye.etat()).isEqualTo(EtatPaiement.LIBERE);
    }

    @Test
    void sansRelecturePossibleAucunSequestreNEstEnvoye() {
        vente.kernel.relectureEnPanne = true;
        Commande commande = commander(AWA, unites(a));

        erreur(payerAvecCode(AWA, commande), 409, "KERNEL_INDISPONIBLE");

        assertThat(vente.kernel.creations.get()).isZero();
        assertThat(etat(commande)).isEqualTo(EtatCommande.EN_ATTENTE);
        assertThat(paiementDe(commande).etat()).isEqualTo(EtatPaiement.ABANDONNE);
    }

    @Test
    void unPlantageApresLaMiseEnSequestreEstRattrape() {
        Commande commande = commander(AWA, unites(a));
        Paiement enCours = plantageApresMiseEnSequestre(commande);

        vente.horloge.avancer(Duration.ofMinutes(6));
        vente.paiementsService.rattraper().block();
        vente.paiementsService.rattraper().block();

        Paiement rattrape = vente.paiements.lignes.get(enCours.id());
        assertThat(rattrape.etat()).isEqualTo(EtatPaiement.LIBERE);
        assertThat(etat(commande)).isEqualTo(EtatCommande.PAYEE);
        assertThat(vente.evenements.deType(EvenementsVente.PAIEMENT_CONFIRME)).hasSize(1);
        assertThat(vente.evenements.deType(EvenementsVente.SEQUESTRE_LIBERE)).hasSize(1);
        assertThat(vente.kernel.liberations.get()).isEqualTo(1);
    }

    @Test
    void deuxVoiesConcurrentesNAppellentLeKernelQuUneFois() {
        Commande commande = commander(AWA, unites(a));
        Paiement enCours = plantageApresMiseEnSequestre(commande);
        var sequestre = vente.kernel.parCommande.get(commande.id());

        // Voie A (la requête) enregistre le séquestre et décide ; voie B (le rattrapage) arrive avec un état périmé.
        Paiement tenu = vente.reglement.tenir(enCours, sequestre).block();
        assertThat(vente.reglement.tenir(enCours, sequestre).block()).isNull();
        Paiement decide = vente.reglement.decider(tenu).block();
        Paiement vuParB = vente.paiementsService.mener(tenu).block();

        assertThat(decide.etat()).isEqualTo(EtatPaiement.LIBERATION);
        assertThat(vuParB.etat()).isEqualTo(EtatPaiement.LIBERATION);
        assertThat(vente.kernel.liberations.get()).isZero();
        assertThat(vente.evenements.deType(EvenementsVente.PAIEMENT_CONFIRME)).hasSize(1);
        // C'est la voie qui a décidé (ou, si elle tombe, le rattrapage) qui libère.
        assertThat(vente.paiementsService.mener(decide).block().etat()).isEqualTo(EtatPaiement.LIBERE);
        assertThat(vente.kernel.liberations.get()).isEqualTo(1);
    }

    @Test
    void deuxCommandesDeLaMemeUniteDonnentUnRemboursementDuDoublon() {
        Commande premiere = commander(AWA, unites(a));
        payer(AWA, premiere);
        // Seconde commande de la même unité, passée par un chemin imprévu (le filet doit la rattraper).
        Instant maintenant = vente.horloge.instant();
        Commande doublon = new Commande(UUID.randomUUID(), AWA, UUID.randomUUID(), EtatCommande.EN_ATTENTE,
                premiere.lignes(), 0, maintenant, maintenant.plus(Duration.ofHours(24)), null);
        vente.commandes.lignes.put(doublon.id(), doublon);

        SuiviPaiement suivi = payer(AWA, doublon);

        assertThat(suivi.paiement().etat()).isEqualTo(EtatPaiement.REMBOURSE);
        assertThat(suivi.paiement().motif()).isEqualTo(Paiement.DOUBLON);
        assertThat(suivi.commande().etat()).isEqualTo(EtatCommande.REMBOURSEE);
        assertThat(etat(premiere)).isEqualTo(EtatCommande.PAYEE);
        assertThat(vente.kernel.liberations.get()).isEqualTo(1);
        assertThat(vente.kernel.remboursements.get()).isEqualTo(1);
        assertThat(vente.evenements.deType(EvenementsVente.PAIEMENT_CONFIRME)).hasSize(2);
        assertThat(vente.evenements.deType(EvenementsVente.SEQUESTRE_LIBERE)).hasSize(1);
        PaiementRembourse rembourse = (PaiementRembourse) vente.evenements.deType(EvenementsVente.PAIEMENT_REMBOURSE)
                .get(0).charge();
        assertThat(rembourse.paiementId()).isEqualTo(suivi.paiement().id());
        assertThat(rembourse.motif()).isEqualTo("DOUBLON");
        assertThat(rembourse.avoirRestitueXaf()).isZero();
        // Remboursée avant toute libération : jamais de facture, rien à annuler.
        erreur(en(AWA, vente.achats.facture(doublon.id())), 422, "FACTURE_INDISPONIBLE");
        assertThat(vente.factures.parCommande).hasSize(1);
        // La situation de l'acheteur ne compte que l'achat libéré.
        assertThat(en(AWA, vente.achats.situation(cours)).block().situation().dejaPaye()).isEqualTo(8_000);
    }

    @Test
    void unCoursRetireAvantLaLiberationEstRembourse() {
        Commande commande = commander(AWA, unites(a));
        plantageApresMiseEnSequestre(commande);
        vente.suiviCatalogue.coursRetire(cours, 1).block();

        vente.horloge.avancer(Duration.ofMinutes(6));
        vente.paiementsService.rattraper().block();

        assertThat(paiementDe(commande).etat()).isEqualTo(EtatPaiement.REMBOURSE);
        assertThat(paiementDe(commande).motif()).isEqualTo(Paiement.COURS_INDISPONIBLE);
        assertThat(etat(commande)).isEqualTo(EtatCommande.REMBOURSEE);
        assertThat(vente.kernel.liberations.get()).isZero();
    }

    @Test
    void uneLiberationAReponsePerdueNEstPasEnvoyeeDeuxFois() {
        vente.kernel.reponseLiberationPerdue = true;
        Commande commande = commander(AWA, unites(a));

        Paiement paye = payer(AWA, commande).paiement();
        vente.horloge.avancer(Duration.ofMinutes(10));
        vente.paiementsService.rattraper().block();

        assertThat(paye.etat()).isEqualTo(EtatPaiement.LIBERE);
        assertThat(vente.kernel.liberations.get()).isEqualTo(1);
        assertThat(vente.evenements.deType(EvenementsVente.SEQUESTRE_LIBERE)).hasSize(1);
    }

    @Test
    void uneLiberationEnPanneEstRepriseParLeRattrapageUneSeuleFois() {
        vente.kernel.liberationEnPanne = true;
        Commande commande = commander(AWA, unites(a));

        SuiviPaiement suivi = payer(AWA, commande);
        // L'accès est accordé (séquestre tenu) même si la libération attend.
        assertThat(suivi.commande().etat()).isEqualTo(EtatCommande.PAYEE);
        assertThat(suivi.paiement().etat()).isEqualTo(EtatPaiement.LIBERATION);
        // La facture suit la libération, pas la mise en séquestre.
        erreur(en(AWA, vente.achats.facture(commande.id())), 422, "FACTURE_INDISPONIBLE");
        assertThat(vente.factures.parCommande).isEmpty();
        assertThat(en(ADMIN, vente.paiementsService.paiementsParEtat(EtatPaiement.LIBERATION, PageDemandee.de(1, 20)))
                .block().total()).isEqualTo(1);

        vente.kernel.liberationEnPanne = false;
        vente.horloge.avancer(Duration.ofMinutes(2));
        vente.paiementsService.rattraper().block();
        vente.paiementsService.rattraper().block();

        assertThat(paiementDe(commande).etat()).isEqualTo(EtatPaiement.LIBERE);
        assertThat(vente.kernel.liberations.get()).isEqualTo(1);
        assertThat(vente.evenements.deType(EvenementsVente.SEQUESTRE_LIBERE)).hasSize(1);
        assertThat(en(AWA, vente.achats.facture(commande.id())).block().montantPaye()).isEqualTo(8_000);
        assertThat(vente.factures.parCommande).hasSize(1);
    }

    @Test
    void leRattrapageRelitUnSequestreDejaLibereSansRenvoyerDOrdre() {
        vente.kernel.liberationEnPanne = true;
        Commande commande = commander(AWA, unites(a));
        payer(AWA, commande);
        // Le release a eu lieu chez Yowyob mais nous ne l'avons pas su.
        var s = vente.kernel.parCommande.get(commande.id());
        vente.kernel.parCommande.put(commande.id(), new Sequestre(s.id(), Sequestre.Statut.LIBERE, s.montant()));
        vente.kernel.liberationEnPanne = false;

        vente.horloge.avancer(Duration.ofMinutes(5));
        vente.paiementsService.rattraper().block();

        assertThat(paiementDe(commande).etat()).isEqualTo(EtatPaiement.LIBERE);
        assertThat(vente.kernel.liberations.get()).isZero();
        assertThat(vente.evenements.deType(EvenementsVente.SEQUESTRE_LIBERE)).hasSize(1);
    }

    @Test
    void leRattrapageNEnvoieRienSurUnSequestreDEtatInconnu() {
        vente.kernel.liberationEnPanne = true;
        Commande commande = commander(AWA, unites(a));
        payer(AWA, commande);
        vente.kernel.liberationEnPanne = false;
        vente.kernel.etatReluInconnu = true;

        vente.horloge.avancer(Duration.ofMinutes(5));
        vente.paiementsService.rattraper().block();
        vente.paiementsService.rattraper().block();

        assertThat(paiementDe(commande).etat()).isEqualTo(EtatPaiement.LIBERATION);
        assertThat(vente.kernel.liberations.get()).isZero();
        assertThat(vente.kernel.remboursements.get()).isZero();
        assertThat(vente.evenements.deType(EvenementsVente.SEQUESTRE_LIBERE)).isEmpty();
    }

    @Test
    void unAdministrateurRembourseUnSequestreBloqueAvantLiberation() {
        vente.kernel.liberationEnPanne = true;
        Commande commande = commander(AWA, unites(a));
        Paiement bloque = payer(AWA, commande).paiement();
        assertThat(bloque.etat()).isEqualTo(EtatPaiement.LIBERATION);

        erreur(en(AWA, vente.paiementsService.rembourserParAdministrateur(bloque.id())), 403, "ACCES_REFUSE");
        Paiement rembourse = en(ADMIN, vente.paiementsService.rembourserParAdministrateur(bloque.id())).block();

        assertThat(rembourse.etat()).isEqualTo(EtatPaiement.REMBOURSE);
        assertThat(rembourse.motif()).isEqualTo(Paiement.PANNE);
        assertThat(etat(commande)).isEqualTo(EtatCommande.REMBOURSEE);
        assertThat(vente.kernel.liberations.get()).isZero();
        assertThat(vente.kernel.remboursements.get()).isEqualTo(1);
        PaiementRembourse evenement = (PaiementRembourse) vente.evenements
                .deType(EvenementsVente.PAIEMENT_REMBOURSE).get(0).charge();
        assertThat(evenement.motif()).isEqualTo("PANNE");
        assertThat(vente.factures.parCommande).isEmpty();
    }

    @Test
    void unSequestreLibereNePeutPlusEtreRembourseParUnAdministrateur() {
        Commande commande = commander(AWA, unites(a));
        Paiement libere = payer(AWA, commande).paiement();

        erreur(en(ADMIN, vente.paiementsService.rembourserParAdministrateur(libere.id())), 409,
                "PAIEMENT_NON_REMBOURSABLE");
        assertThat(vente.kernel.remboursements.get()).isZero();
    }

    @Test
    void seulLAdministrateurVoitLesPaiementsParEtat() {
        erreur(en(AWA, vente.paiementsService.paiementsParEtat(EtatPaiement.TENU, PageDemandee.de(1, 20))), 403,
                "ACCES_REFUSE");
    }

    @Test
    void uneCommandeNonPayeeExpireApres24Heures() {
        Commande commande = commander(AWA, unites(a));

        vente.horloge.avancer(Duration.ofHours(24));
        vente.paiementsService.expirerCommandes().block();

        assertThat(etat(commande)).isEqualTo(EtatCommande.EXPIREE);
        assertThat(vente.commandes.reservations).isEmpty();
        erreur(en(AWA, vente.paiementsService.demanderCode(commande.id())), 409, "COMMANDE_NON_PAYABLE");
    }

    // ------------------------------------------------------------------ total plafonné (T3, T4) et règle 2.6

    @Test
    void quelQueSoitLOrdreLeCoursCompletCouteExactementP() {
        acheter(AWA, unites(a));
        acheter(AWA, unites(b));
        acheter(AWA, unites(c, d, e));
        acheter(AWA, unites(f));
        acheter(BOB, new Article(cours, Set.of(), true));

        assertThat(en(AWA, vente.achats.situation(cours)).block().situation().dejaPaye()).isEqualTo(11_000);
        assertThat(en(BOB, vente.achats.situation(cours)).block().situation().dejaPaye()).isEqualTo(11_000);
        assertThat(en(AWA, vente.achats.situation(cours)).block().coursCompletDetenu()).isTrue();
        assertThat(en(AWA, vente.achats.situation(cours)).block().complement()).isZero();
    }

    @Test
    void uneUniteAjouteeApresLAchatDuCoursCompletNEstPasFacturee() {
        // Point 11 de la revue (règle 2.6).
        acheter(BOB, new Article(cours, Set.of(), true));
        UUID ajoutee = UUID.randomUUID();
        vente.suiviCatalogue.coursPublie(new CoursVendable(cours, VENDEUR, 2, true, Set.of(a, b, c, d, e, f, ajoutee)))
                .block();
        en(VENDEUR, vente.offres.fixer(cours, new FixerOffreCommande(12_000, List.of(
                new UniteTarifee(a, 8_000), new UniteTarifee(b, 8_000), new UniteTarifee(c, 1_000),
                new UniteTarifee(d, 1_000), new UniteTarifee(e, 1_000), new UniteTarifee(f, 1_000),
                new UniteTarifee(ajoutee, 2_000)), ModeVente.MIXTE, Set.of()))).block();

        erreur(en(BOB, vente.achats.etablirDevis(new EtablirDevisCommande(List.of(
                new Article(cours, Set.of(ajoutee), false))))), 422, "ARTICLE_DEJA_POSSEDE");
        var situation = en(BOB, vente.achats.situation(cours)).block();
        assertThat(situation.coursCompletDetenu()).isTrue();
        assertThat(situation.complement()).isZero();
    }

    // ------------------------------------------------------------------ compte supprimé (point 17)

    @Test
    void laSuppressionDuCompteAnonymiseApresLesPaiementsEnCours() {
        Commande commande = commander(AWA, unites(a));

        // Une commande attend son paiement : l'anonymisation est refusée, le relais la représentera.
        StepVerifier.create(vente.suiviCatalogue.anonymiserAcheteur(AWA)).expectError().verify();

        Paiement paiement = payer(AWA, commande).paiement();
        vente.suiviCatalogue.anonymiserAcheteur(AWA).block();

        Paiement anonyme = vente.paiements.lignes.get(paiement.id());
        assertThat(anonyme.portefeuilles().acheteur()).isEqualTo("anonyme");
        assertThat(anonyme.acheteurId()).startsWith("anonyme-");
        assertThat(vente.commandes.lignes.get(commande.id()).acheteurId()).isEqualTo(anonyme.acheteurId());
    }
}
