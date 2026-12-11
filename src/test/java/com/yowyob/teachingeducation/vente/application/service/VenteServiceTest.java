package com.yowyob.teachingeducation.vente.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.yowyob.teachingeducation.shared.web.ErreurApplication;
import com.yowyob.teachingeducation.vente.application.port.in.AcheterUseCase.Article;
import com.yowyob.teachingeducation.vente.application.port.in.AcheterUseCase.CommandePassee;
import com.yowyob.teachingeducation.vente.application.port.in.AcheterUseCase.EtablirDevisCommande;
import com.yowyob.teachingeducation.vente.application.port.in.GererOffreUseCase.FixerOffreCommande;
import com.yowyob.teachingeducation.vente.application.port.in.PayerUseCase.PaiementDemande;
import com.yowyob.teachingeducation.vente.application.port.in.PayerUseCase.PayerCommande;
import com.yowyob.teachingeducation.vente.application.service.EvenementsVente.PaiementConfirme;
import com.yowyob.teachingeducation.vente.domain.Commande;
import com.yowyob.teachingeducation.vente.domain.CoursVendable;
import com.yowyob.teachingeducation.vente.domain.DevisAchat;
import com.yowyob.teachingeducation.vente.domain.EtatCommande;
import com.yowyob.teachingeducation.vente.domain.EtatPaiement;
import com.yowyob.teachingeducation.vente.domain.EtatPrestataire;
import com.yowyob.teachingeducation.vente.domain.Operateur;
import com.yowyob.teachingeducation.vente.domain.Paiement;
import com.yowyob.teachingeducation.vente.domain.UniteTarifee;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

/**
 * Parcours d'achat complet sur des ports en mémoire : CU35, CU28, CU29, CU30, CU10 et règle 3.3.
 * Les cas T11 du modèle mathématique (confirmations rejouées, achats concurrents, débit tardif)
 * sont ici ; les transactions et le SQL sont vérifiés par VenteIntegrationTest.
 */
class VenteServiceTest {

    private static final String VENDEUR = "vendeur-1";
    private static final String AWA = "awa";
    private static final String BOB = "bob";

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
        en(VENDEUR, vente.offres.fixer(cours, new FixerOffreCommande(11_000, List.of(
                new UniteTarifee(a, 8_000), new UniteTarifee(b, 8_000), new UniteTarifee(c, 1_000),
                new UniteTarifee(d, 1_000), new UniteTarifee(e, 1_000), new UniteTarifee(f, 1_000))))).block();
    }

    // ------------------------------------------------------------------ outils

    private static <T> Mono<T> en(String utilisateur, Mono<T> appel) {
        Jwt jwt = Jwt.withTokenValue("jeton").header("alg", "none").subject(utilisateur)
                .claim("preferredUsername", utilisateur).build();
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

    private Paiement payer(String qui, Commande commande) {
        return en(qui, vente.paiementsService.payer(commande.id(), new PayerCommande(Operateur.MTN, "677123456")))
                .block().paiement();
    }

    private Commande verifierEtRelire(String qui, Paiement p) {
        return en(qui, vente.paiementsService.verifier(p.id())).block().commande();
    }

    private Commande acheter(String qui, Article... articles) {
        Commande commande = commander(qui, articles);
        return verifierEtRelire(qui, payer(qui, commande));
    }

    // ------------------------------------------------------------------ offre (CU35)

    @Test
    void seulLeVendeurFixeLesPrix() {
        erreur(en(BOB, vente.offres.fixer(cours, new FixerOffreCommande(11_000, List.of()))), 403, "ACCES_REFUSE");
    }

    @Test
    void uneOffreInvalideEstRefuseeAvecSonCode() {
        erreur(en(VENDEUR, vente.offres.fixer(cours, new FixerOffreCommande(5_000, List.of(
                new UniteTarifee(a, 8_000), new UniteTarifee(b, 8_000), new UniteTarifee(c, 1_000),
                new UniteTarifee(d, 1_000), new UniteTarifee(e, 1_000), new UniteTarifee(f, 1_000))))),
                422, "PRIX_COMPLET_TROP_BAS");
    }

    @Test
    void lOffrePubliqueEstEnVente() {
        var offre = vente.offres.consulter(cours).block();
        assertThat(offre.enVente()).isTrue();
        assertThat(offre.offre().version()).isEqualTo(1);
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
    void deuxPaniersNeReserventPasLaMemeUnite() {
        DevisAchat premier = devis(AWA, unites(a));
        DevisAchat second = devis(AWA, unites(a, b));
        en(AWA, vente.achats.passerCommande(premier.id())).block();

        erreur(en(AWA, vente.achats.passerCommande(second.id())), 409, "UNITE_DEJA_RESERVEE");
    }

    @Test
    void lesCommandesDUnAutreSontIntrouvables() {
        Commande commande = commander(AWA, unites(a));

        erreur(en(BOB, vente.achats.consulterCommande(commande.id())), 404, "RESSOURCE_INTROUVABLE");
        erreur(en(BOB, vente.paiementsService.payer(commande.id(), new PayerCommande(Operateur.MTN, "677123456"))),
                404, "RESSOURCE_INTROUVABLE");
    }

    // ------------------------------------------------------------------ paiement (CU10)

    @Test
    void unPaiementConfirmeRegleLaCommandeEmetLaFactureEtPublieUnEvenement() {
        Commande commande = commander(AWA, unites(a, b));
        Paiement paiement = payer(AWA, commande);

        Commande reglee = verifierEtRelire(AWA, paiement);

        assertThat(reglee.etat()).isEqualTo(EtatCommande.PAYEE);
        assertThat(vente.commandes.reservations).isEmpty();
        assertThat(en(AWA, vente.achats.facture(commande.id())).block().montantPaye()).isEqualTo(10_240);
        List<?> evenements = vente.evenements.deType(EvenementsVente.PAIEMENT_CONFIRME);
        assertThat(evenements).hasSize(1);
        PaiementConfirme charge = (PaiementConfirme) vente.evenements.deType(EvenementsVente.PAIEMENT_CONFIRME).get(0)
                .charge();
        assertThat(charge.montantTotalXaf()).isEqualTo(10_240);
        assertThat(charge.sousCommandes()).hasSize(1);
        assertThat(charge.sousCommandes().get(0).vendeurId()).isEqualTo(VENDEUR);
        assertThat(charge.sousCommandes().get(0).unites()).containsExactlyInAnyOrder(a, b);
    }

    @Test
    void cinqConfirmationsIdentiquesNOntQuUnEffet() {
        Commande commande = commander(AWA, unites(a));
        Paiement paiement = payer(AWA, commande);

        for (int i = 0; i < 5; i++) {
            verifierEtRelire(AWA, paiement);
            vente.paiementsService.rapprocher().block();
        }

        assertThat(vente.evenements.publies).hasSize(1);
        assertThat(vente.factures.parCommande).hasSize(1);
        assertThat(vente.avoirs.mouvements).isEmpty();
    }

    @Test
    void payerDeuxFoisRenvoieLeMemePaiementSansSecondDebit() {
        Commande commande = commander(AWA, unites(a));
        vente.prestataire.etat = EtatPrestataire.EN_COURS;

        PaiementDemande premier = en(AWA, vente.paiementsService.payer(commande.id(),
                new PayerCommande(Operateur.MTN, "677123456"))).block();
        PaiementDemande second = en(AWA, vente.paiementsService.payer(commande.id(),
                new PayerCommande(Operateur.ORANGE, "699000000"))).block();

        assertThat(premier.cree()).isTrue();
        assertThat(second.cree()).isFalse();
        assertThat(second.paiement().id()).isEqualTo(premier.paiement().id());
        assertThat(vente.prestataire.demandes.get()).isEqualTo(1);
    }

    @Test
    void unPrestataireInjoignableLaisseRejouerLaDemandeAvecLaMemeCle() {
        Commande commande = commander(AWA, unites(a));
        vente.prestataire.enPanne = true;
        StepVerifier.create(en(AWA, vente.paiementsService.payer(commande.id(),
                new PayerCommande(Operateur.MTN, "677123456")))).expectError().verify();

        vente.prestataire.enPanne = false;
        Paiement paiement = payer(AWA, commande);

        assertThat(paiement.sessionId()).isNotNull();
        assertThat(vente.paiements.lignes).hasSize(1);
    }

    @Test
    void unRefusFaitEchouerLaCommandeEtLibereLesUnites() {
        Commande commande = commander(AWA, unites(a));
        vente.prestataire.etat = EtatPrestataire.ECHOUE;

        Commande echouee = verifierEtRelire(AWA, payer(AWA, commande));

        assertThat(echouee.etat()).isEqualTo(EtatCommande.ECHOUEE);
        assertThat(vente.commandes.reservations).isEmpty();
        assertThat(vente.evenements.publies).isEmpty();
    }

    @Test
    void unDebitIncoherentNAccordeRien() {
        Commande commande = commander(AWA, unites(a));
        vente.prestataire.ecartMontant = 1;

        Commande enAttente = verifierEtRelire(AWA, payer(AWA, commande));

        assertThat(enAttente.etat()).isEqualTo(EtatCommande.EN_ATTENTE);
        assertThat(vente.evenements.publies).isEmpty();
    }

    @Test
    void sansNouvelleLePaiementDevientInconnuPuisEstRapproche() {
        Commande commande = commander(AWA, unites(a));
        vente.prestataire.etat = EtatPrestataire.EN_COURS;
        Paiement paiement = payer(AWA, commande);

        vente.horloge.avancer(Duration.ofMinutes(3));
        vente.paiementsService.rapprocher().block();
        assertThat(vente.paiements.lignes.get(paiement.id()).etat()).isEqualTo(EtatPaiement.INCONNU);

        vente.prestataire.etat = EtatPrestataire.CONFIRME;
        vente.horloge.avancer(Duration.ofMinutes(15));
        vente.paiementsService.rapprocher().block();
        assertThat(vente.commandes.lignes.get(commande.id()).etat()).isEqualTo(EtatCommande.PAYEE);
    }

    // ------------------------------------------------------------------ expiration et débit tardif (règle 3.3)

    @Test
    void uneCommandeNonPayeeExpireApres24Heures() {
        Commande commande = commander(AWA, unites(a));

        vente.horloge.avancer(Duration.ofHours(24));
        vente.paiementsService.expirerCommandes().block();

        assertThat(vente.commandes.lignes.get(commande.id()).etat()).isEqualTo(EtatCommande.EXPIREE);
        assertThat(vente.commandes.reservations).isEmpty();
        erreur(en(AWA, vente.paiementsService.payer(commande.id(), new PayerCommande(Operateur.MTN, "677123456"))),
                409, "COMMANDE_NON_PAYABLE");
    }

    @Test
    void unDebitTardifEstHonoreSiLesUnitesNeSontPasDetenues() {
        Commande commande = commander(AWA, unites(a));
        vente.prestataire.etat = EtatPrestataire.EN_COURS;
        Paiement paiement = payer(AWA, commande);
        vente.horloge.avancer(Duration.ofHours(25));
        vente.paiementsService.expirerCommandes().block();

        vente.prestataire.etat = EtatPrestataire.CONFIRME;
        Commande reglee = verifierEtRelire(AWA, paiement);

        assertThat(reglee.etat()).isEqualTo(EtatCommande.PAYEE);
        assertThat(vente.evenements.deType(EvenementsVente.PAIEMENT_CONFIRME)).hasSize(1);
    }

    @Test
    void unDebitTardifSurDesUnitesAcquisesEntreTempsDevientUnAvoir() {
        Commande premiere = commander(AWA, unites(a));
        vente.prestataire.etat = EtatPrestataire.EN_COURS;
        Paiement tardif = payer(AWA, premiere);
        vente.horloge.avancer(Duration.ofHours(25));
        vente.paiementsService.expirerCommandes().block();
        // Entre-temps, Awa rachète A par une autre commande, payée.
        vente.prestataire.etat = EtatPrestataire.CONFIRME;
        acheter(AWA, unites(a));

        Commande compensee = verifierEtRelire(AWA, tardif);

        assertThat(compensee.etat()).isEqualTo(EtatCommande.COMPENSEE);
        assertThat(en(AWA, vente.achats.soldeAvoir()).block()).isEqualTo(8_000);
        assertThat(vente.evenements.deType(EvenementsVente.PAIEMENT_CONVERTI_EN_AVOIR)).hasSize(1);
        // Rejouer la confirmation ne crée pas un second avoir.
        verifierEtRelire(AWA, tardif);
        assertThat(en(AWA, vente.achats.soldeAvoir()).block()).isEqualTo(8_000);
    }

    @Test
    void lAvoirEstDeduitDeLaCommandeSuivanteEtPeutLaRegler() {
        // Avoir de 8 000 obtenu par un débit tardif non honoré.
        unDebitTardifSurDesUnitesAcquisesEntreTempsDevientUnAvoir();

        // Awa détient A (payé 8 000) : B coûte 2 240, entièrement couvert par l'avoir.
        Commande commande = commander(AWA, unites(b));

        assertThat(commande.etat()).isEqualTo(EtatCommande.PAYEE);
        assertThat(commande.avoirUtilise()).isEqualTo(2_240);
        assertThat(commande.montantAPayer()).isZero();
        assertThat(en(AWA, vente.achats.soldeAvoir()).block()).isEqualTo(8_000 - 2_240);
        PaiementConfirme charge = (PaiementConfirme) vente.evenements.publies.get(
                EvenementsVente.clePaiementConfirme(vente.paiements.lignes.values().stream()
                        .filter(p -> p.commandeId().equals(commande.id())).findFirst().orElseThrow().id())).charge();
        assertThat(charge.operateur()).isEqualTo("AVOIR");
        assertThat(charge.avoirUtiliseXaf()).isEqualTo(2_240);
    }

    @Test
    void lAvoirRetenuParUneCommandeEchoueeOuExpireeEstRendu() {
        unDebitTardifSurDesUnitesAcquisesEntreTempsDevientUnAvoir();
        // Un second cours, plus cher que l'avoir : 8 000 d'avoir et 2 000 à payer.
        UUID autreCours = UUID.randomUUID();
        UUID x = UUID.randomUUID();
        UUID y = UUID.randomUUID();
        vente.suiviCatalogue.coursPublie(new CoursVendable(autreCours, VENDEUR, 1, true, Set.of(x, y))).block();
        en(VENDEUR, vente.offres.fixer(autreCours, new FixerOffreCommande(15_000,
                List.of(new UniteTarifee(x, 10_000), new UniteTarifee(y, 10_000))))).block();

        Commande refusee = commander(AWA, new Article(autreCours, Set.of(x), false));
        assertThat(refusee.avoirUtilise()).isEqualTo(8_000);
        assertThat(refusee.montantAPayer()).isEqualTo(2_000);
        assertThat(en(AWA, vente.achats.soldeAvoir()).block()).isZero();

        vente.prestataire.etat = EtatPrestataire.ECHOUE;
        assertThat(verifierEtRelire(AWA, payer(AWA, refusee)).etat()).isEqualTo(EtatCommande.ECHOUEE);
        assertThat(en(AWA, vente.achats.soldeAvoir()).block()).isEqualTo(8_000);

        Commande oubliee = commander(AWA, new Article(autreCours, Set.of(x), false));
        assertThat(en(AWA, vente.achats.soldeAvoir()).block()).isZero();
        vente.horloge.avancer(Duration.ofHours(24));
        vente.paiementsService.expirerCommandes().block();
        assertThat(vente.commandes.lignes.get(oubliee.id()).etat()).isEqualTo(EtatCommande.EXPIREE);
        assertThat(en(AWA, vente.achats.soldeAvoir()).block()).isEqualTo(8_000);
    }

    // ------------------------------------------------------------------ total plafonné (T3, T4)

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
    void laSuppressionDuCompteEffaceLesNumeros() {
        Commande commande = commander(AWA, unites(a));
        Paiement paiement = payer(AWA, commande);

        vente.suiviCatalogue.anonymiserAcheteur(AWA).block();

        assertThat(vente.paiements.lignes.get(paiement.id()).numero()).isNull();
        assertThat(vente.commandes.lignes).containsKey(commande.id());
    }
}
