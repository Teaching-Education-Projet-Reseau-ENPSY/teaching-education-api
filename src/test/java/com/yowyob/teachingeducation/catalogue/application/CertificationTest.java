package com.yowyob.teachingeducation.catalogue.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.yowyob.teachingeducation.catalogue.application.evenement.DocumentEmis;
import com.yowyob.teachingeducation.catalogue.application.port.in.CertifierUseCase.EmissionCommande;
import com.yowyob.teachingeducation.catalogue.application.port.in.CertifierUseCase.Eligible;
import com.yowyob.teachingeducation.catalogue.application.port.in.CertifierUseCase.FiltreDocuments;
import com.yowyob.teachingeducation.catalogue.application.port.in.CertifierUseCase.RegleCommande;
import com.yowyob.teachingeducation.catalogue.application.port.out.MandatsCertificationPort;
import com.yowyob.teachingeducation.catalogue.application.port.out.NotificationsPort;
import com.yowyob.teachingeducation.catalogue.application.port.out.ProgressionPort;
import com.yowyob.teachingeducation.catalogue.application.service.CertificationService;
import com.yowyob.teachingeducation.catalogue.application.service.SuiviCertificationService;
import com.yowyob.teachingeducation.catalogue.application.service.UnitesService;
import com.yowyob.teachingeducation.catalogue.application.service.VerificationService;
import com.yowyob.teachingeducation.catalogue.domain.CodeDocument;
import com.yowyob.teachingeducation.catalogue.domain.DocumentCertification;
import com.yowyob.teachingeducation.catalogue.domain.DocumentPdf;
import com.yowyob.teachingeducation.catalogue.domain.EtatDocument;
import com.yowyob.teachingeducation.catalogue.domain.EtatEmetteur;
import com.yowyob.teachingeducation.catalogue.domain.ResultatPublie;
import com.yowyob.teachingeducation.catalogue.domain.TypeDocument;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Certification (CU40 à CU43) : règles, éligibilité, délivrance, révocation et vérification publique. */
class CertificationTest extends CatalogueTestBase {

    private static final String PROGRAMME = "prog-2026";

    private final FausseCertification certification = new FausseCertification();
    private final FausseProgression progression = new FausseProgression();
    private final boolean[] mandat = {false};
    private final MandatsCertificationPort mandats = (i, c, d) -> Mono.just(mandat[0]);
    private final FaussesNotifications notifications = new FaussesNotifications();
    /** État des institutions chez M3 et résultats définitifs chez M5 (lus quand aucun événement n'est reçu). */
    private final java.util.Map<UUID, EtatEmetteur> etatsM3 = new java.util.HashMap<>();
    private final java.util.Map<String, ResultatPublie> resultatsM5 = new java.util.HashMap<>();
    private final CertificationService certifier = new CertificationService(new com.yowyob.teachingeducation.shared
            .securite.ContexteRequete(autorisations), depot, certification, progression, mandats, evenements, journal,
            i -> Mono.justOrEmpty(etatsM3.get(i)), (i, e, p, sem) -> Mono.justOrEmpty(resultatsM5.get(e + "/" + sem)));
    private final VerificationService verification = new VerificationService(certification,
            i -> Mono.justOrEmpty(etatsM3.get(i)));
    private final SuiviCertificationService suivi = new SuiviCertificationService(certification,
            new FaussesReconnaissances(), notifications);

    private UUID cours;

    @BeforeEach
    void coursDeCampusPublie() {
        autorisations.donner("admin-a", institutionA, RoleCampus.ADMINISTRATEUR);
        autorisations.donner("admin-b", institutionB, RoleCampus.ADMINISTRATEUR);
        cours = coursCampusEnRevue("formateur1");
        dans(moderation.publier(cours), "admin-a", institutionA).block();
    }

    private void verifiee(UUID institution) {
        suivi.etatInstitution(institution, EtatEmetteur.VERIFIEE, Instant.now()).block();
    }

    private <T> T admin(Mono<T> mono) {
        return dans(mono, "admin-a", institutionA).block();
    }

    private void regleComplete() {
        verifiee(institutionA);
        admin(certifier.definirRegle(cours, new RegleCommande(true, true, BigDecimal.valueOf(10), PROGRAMME, null, null)));
    }

    private DocumentCertification attestation(String titulaire) {
        progression.terminer(titulaire);
        return admin(certifier.emettre(cours, new EmissionCommande(TypeDocument.ATTESTATION_SUIVI, titulaire,
                "Awa Ndiaye")));
    }

    private void resultat(String etudiant, String semestre, double moyenne, boolean valide, Instant recu) {
        suivi.resultatPublie("resultats-publies:" + UUID.randomUUID(), new ResultatPublie(institutionA, etudiant,
                PROGRAMME, semestre, BigDecimal.valueOf(moyenne), 30, valide, recu)).block();
    }

    // ------------------------------------------------------------------ règles (CU41)

    @Test
    void uneInstitutionNonVerifieeNeDefinitPasDeRegle() {
        assertThatThrownBy(() -> admin(certifier.definirRegle(cours, new RegleCommande(true, false, null, null, null,
                null)))).isInstanceOfSatisfying(Erreurs.RegleMetier.class,
                        e -> assertThat(e.code()).isEqualTo("EMETTEUR_NON_HABILITE"));

        suivi.etatInstitution(institutionA, EtatEmetteur.SUSPENDUE, Instant.now()).block();
        assertThatThrownBy(() -> admin(certifier.definirRegle(cours, new RegleCommande(true, false, null, null, null,
                null)))).isInstanceOf(Erreurs.RegleMetier.class);
    }

    @Test
    void uneInstitutionVerifieeAvantLeDeploiementEstLueChezM3EtGardeeDansLeMiroir() {
        etatsM3.put(institutionA, EtatEmetteur.VERIFIEE);

        assertThat(admin(certifier.definirRegle(cours, new RegleCommande(true, false, null, null, null, null)))
                .numero()).isEqualTo(1);
        assertThat(verification.emetteur(institutionA).block().etat()).isEqualTo(EtatEmetteur.VERIFIEE);
        assertThat(certification.emetteur(institutionA).block().etat()).isEqualTo(EtatEmetteur.VERIFIEE);

        // un événement réel de M3, même daté d'avant, remplace l'état lu
        suivi.etatInstitution(institutionA, EtatEmetteur.SUSPENDUE, Instant.parse("2026-01-01T00:00:00Z")).block();
        assertThat(certification.emetteur(institutionA).block().etat()).isEqualTo(EtatEmetteur.SUSPENDUE);
    }

    @Test
    void desResultatsPubliesAvantLeDeploiementSontLusChezM5() {
        verifiee(institutionA);
        admin(certifier.definirRegle(cours, new RegleCommande(false, true, BigDecimal.valueOf(10), PROGRAMME, "S1",
                null)));
        progression.terminer("etudiant1");
        assertThatThrownBy(() -> admin(certifier.emettre(cours, new EmissionCommande(TypeDocument.CERTIFICAT_REUSSITE,
                "etudiant1", "Awa Ndiaye")))).isInstanceOf(Erreurs.RegleMetier.class);

        resultatsM5.put("etudiant1/S1", new ResultatPublie(institutionA, "etudiant1", PROGRAMME, "S1",
                BigDecimal.valueOf(13.5), 30, true, Instant.now()));
        DocumentCertification d = admin(certifier.emettre(cours, new EmissionCommande(TypeDocument.CERTIFICAT_REUSSITE,
                "etudiant1", "Awa Ndiaye")));
        assertThat(d.moyenne()).isEqualByComparingTo("13.50");
    }

    @Test
    void laRegleSeDefinitSurLaVersionPublieeEtSeRemplaceAvecSaRevision() {
        verifiee(institutionA);
        var regle = admin(certifier.definirRegle(cours, new RegleCommande(true, false, null, null, null, null)));
        assertThat(regle.numero()).isEqualTo(1);
        assertThat(regle.revision()).isEqualTo(1);

        assertThatThrownBy(() -> admin(certifier.definirRegle(cours, new RegleCommande(true, true, null, PROGRAMME, null,
                null)))).isInstanceOfSatisfying(Erreurs.RegleMetier.class,
                        e -> assertThat(e.code()).isEqualTo("REGLE_INVALIDE"));
        assertThatThrownBy(() -> admin(certifier.definirRegle(cours, new RegleCommande(true, true,
                BigDecimal.valueOf(12), PROGRAMME, null, 99L)))).isInstanceOfSatisfying(Erreurs.Conflit.class,
                        e -> assertThat(e.code()).isEqualTo("REVISION_DEPASSEE"));

        var remplacee = admin(certifier.definirRegle(cours, new RegleCommande(false, true, BigDecimal.valueOf(12),
                PROGRAMME, "S1", 1L)));
        assertThat(remplacee.id()).isEqualTo(regle.id());
        assertThat(remplacee.attestation()).isFalse();
        assertThat(remplacee.revision()).isEqualTo(2);
        assertThat(journal.lignes()).contains("admin-a:CERTIFICATION_REGLE_DEFINIE:" + cours);
    }

    @Test
    void onNeCertifiePasLeCoursDUneAutreInstitutionNiUnCoursPublicSansMandat() {
        verifiee(institutionB);
        UUID publie = coursPublicPublie("auteur1");

        assertThatThrownBy(() -> dans(certifier.definirRegle(cours, new RegleCommande(true, false, null, null, null,
                null)), "admin-b", institutionB).block()).isInstanceOf(Erreurs.RessourceIntrouvable.class);
        assertThatThrownBy(() -> dans(certifier.definirRegle(publie, new RegleCommande(true, false, null, null, null,
                null)), "admin-b", institutionB).block()).isInstanceOf(Erreurs.RessourceIntrouvable.class);
        assertThatThrownBy(() -> dans(certifier.regle(cours), "formateur1", institutionA).block())
                .isInstanceOf(Erreurs.AccesRefuse.class);

        // avec un mandat (partenariat M8), le cours public devient certifiable
        mandat[0] = true;
        assertThat(dans(certifier.definirRegle(publie, new RegleCommande(true, false, null, null, null, null)),
                "admin-b", institutionB).block().coursId()).isEqualTo(publie);
    }

    // ------------------------------------------------------------------ délivrance (CU42)

    @Test
    void uneAttestationExigeLesUnitesObligatoiresTermineesEtProduitUnDocumentVerifiable() {
        regleComplete();
        assertThatThrownBy(() -> admin(certifier.emettre(cours, new EmissionCommande(TypeDocument.ATTESTATION_SUIVI,
                "etudiant1", "Awa Ndiaye")))).isInstanceOfSatisfying(Erreurs.RegleMetier.class,
                        e -> assertThat(e.code()).isEqualTo("NON_ELIGIBLE"));

        DocumentCertification d = attestation("etudiant1");

        assertThat(d.code()).matches("[A-Z2-7]{20}");
        assertThat(d.etatEmetteur()).isEqualTo(EtatEmetteur.VERIFIEE);
        assertThat(d.empreinte()).isEqualTo(DocumentPdf.empreinte(DocumentPdf.generer(d)));
        assertThat(d.moyenne()).isNull();
        var emis = evenements.de("certification.document.emis");
        assertThat(emis).hasSize(1);
        assertThat(emis.get(0).cleIdempotence()).isEqualTo("document-emis:" + d.id());
        assertThat(((DocumentEmis) emis.get(0).charge()).titulaireId()).isEqualTo("etudiant1");
        assertThat(journal.lignes()).contains("admin-a:CERTIFICATION_DOCUMENT_EMIS:" + cours);

        // un second document valide du même type est refusé par l'index unique (409 par le socle)
        assertThatThrownBy(() -> attestation("etudiant1")).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void unCertificatExigeDesResultatsValidesAuSeuilEtRetientLeDernierResultat() {
        regleComplete();
        progression.terminer("etudiant1");
        Instant t0 = Instant.parse("2026-06-01T10:00:00Z");
        resultat("etudiant1", "S1", 8.5, false, t0);
        resultat("etudiant1", "S2", 14, true, t0);
        EmissionCommande certificat = new EmissionCommande(TypeDocument.CERTIFICAT_REUSSITE, "etudiant1", "Awa Ndiaye");

        assertThatThrownBy(() -> admin(certifier.emettre(cours, certificat)))
                .isInstanceOfSatisfying(Erreurs.RegleMetier.class, e -> assertThat(e.code()).isEqualTo("NON_ELIGIBLE"));
        assertThat(admin(certifier.eligibles(cours, TypeDocument.CERTIFICAT_REUSSITE).collectList())).isEmpty();

        // rattrapage publié plus tard : le dernier résultat du semestre fait foi
        resultat("etudiant1", "S1", 11, true, t0.plusSeconds(3600));
        assertThat(admin(certifier.eligibles(cours, TypeDocument.CERTIFICAT_REUSSITE).collectList()))
                .containsExactly(new Eligible("etudiant1", new BigDecimal("12.50")));
        DocumentCertification d = admin(certifier.emettre(cours, certificat));
        assertThat(d.moyenne()).isEqualByComparingTo("12.50");
        assertThat(d.seuil()).isEqualByComparingTo("10");
    }

    @Test
    void unEmetteurSuspenduNeDelivrePlusEtUnTypeHorsRegleEstRefuse() {
        verifiee(institutionA);
        admin(certifier.definirRegle(cours, new RegleCommande(true, false, null, null, null, null)));
        progression.terminer("etudiant1");

        assertThatThrownBy(() -> admin(certifier.emettre(cours, new EmissionCommande(TypeDocument.CERTIFICAT_REUSSITE,
                "etudiant1", "Awa")))).isInstanceOfSatisfying(Erreurs.RegleMetier.class,
                        e -> assertThat(e.code()).isEqualTo("TYPE_NON_PREVU"));

        suivi.etatInstitution(institutionA, EtatEmetteur.SUSPENDUE, Instant.now().plusSeconds(1)).block();
        assertThatThrownBy(() -> attestation("etudiant1")).isInstanceOfSatisfying(Erreurs.RegleMetier.class,
                e -> assertThat(e.code()).isEqualTo("EMETTEUR_NON_HABILITE"));
        assertThat(certification.tous()).isEmpty();
    }

    @Test
    void unEvenementAncienNeRemplacePasUnEtatPlusRecentEtUneRevocationEstDefinitive() {
        Instant t = Instant.parse("2026-06-01T10:00:00Z");
        suivi.etatInstitution(institutionA, EtatEmetteur.SUSPENDUE, t).block();
        suivi.etatInstitution(institutionA, EtatEmetteur.VERIFIEE, t.minusSeconds(60)).block();
        assertThat(verification.emetteur(institutionA).block().etat()).isEqualTo(EtatEmetteur.SUSPENDUE);

        suivi.etatInstitution(institutionA, EtatEmetteur.REVOQUEE, t.plusSeconds(60)).block();
        suivi.etatInstitution(institutionA, EtatEmetteur.VERIFIEE, t.plusSeconds(120)).block();
        assertThat(verification.emetteur(institutionA).block().etat()).isEqualTo(EtatEmetteur.REVOQUEE);
        assertThat(verification.emetteur(UUID.randomUUID()).block().etat()).isEqualTo(EtatEmetteur.INCONNUE);
    }

    // ------------------------------------------------------------------ révocation (CU43) et vérification (CU40)

    @Test
    void laRevocationEstMotiveeUniqueEtAnnoncee() {
        regleComplete();
        DocumentCertification d = attestation("etudiant1");

        assertThatThrownBy(() -> admin(certifier.revoquer(d.id(), " "))).isInstanceOfSatisfying(
                Erreurs.RegleMetier.class, e -> assertThat(e.code()).isEqualTo("MOTIF_OBLIGATOIRE"));
        assertThatThrownBy(() -> dans(certifier.revoquer(d.id(), "Fraude"), "admin-b", institutionB).block())
                .isInstanceOf(Erreurs.RessourceIntrouvable.class);

        DocumentCertification revoque = admin(certifier.revoquer(d.id(), "Fraude avérée"));
        assertThat(revoque.etat()).isEqualTo(EtatDocument.REVOQUE);
        assertThat(revoque.revoquePar()).isEqualTo("admin-a");
        assertThat(evenements.de("certification.document.revoque")).hasSize(1);
        assertThatThrownBy(() -> admin(certifier.revoquer(d.id(), "Encore"))).isInstanceOfSatisfying(
                Erreurs.RegleMetier.class, e -> assertThat(e.code()).isEqualTo("DOCUMENT_DEJA_REVOQUE"));

        // révoqué : vérification possible, PDF non servi ; un nouveau document peut être délivré
        assertThat(verification.verifier(d.code()).block().document().etat()).isEqualTo(EtatDocument.REVOQUE);
        assertThatThrownBy(() -> verification.pdf(d.code()).block()).isInstanceOf(Erreurs.RessourceIntrouvable.class);
        assertThat(attestation("etudiant1").estValide()).isTrue();
    }

    @Test
    void laVerificationPubliqueControleLIntegriteEtLEtatDeLEmetteur() {
        regleComplete();
        DocumentCertification d = attestation("etudiant1");

        var v = verification.verifier(CodeDocument.lisible(d.code()).toLowerCase()).block();
        assertThat(v.integre()).isTrue();
        assertThat(v.emetteurActuel().etat()).isEqualTo(EtatEmetteur.VERIFIEE);

        // campus suspendu ensuite : la vérification marche, l'état actuel et l'état à l'émission diffèrent
        suivi.etatInstitution(institutionA, EtatEmetteur.SUSPENDUE, Instant.now().plusSeconds(5)).block();
        v = verification.verifier(d.code()).block();
        assertThat(v.emetteurActuel().etat()).isEqualTo(EtatEmetteur.SUSPENDUE);
        assertThat(v.document().etatEmetteur()).isEqualTo(EtatEmetteur.VERIFIEE);

        byte[] pdf = verification.pdf(d.code()).block();
        assertThat(new String(pdf, 0, 8, StandardCharsets.ISO_8859_1)).startsWith("%PDF-1.4");
        assertThat(verification.comparerEmpreinte(d.code(), DocumentPdf.empreinte(pdf)).block()).isTrue();
        assertThat(verification.comparerEmpreinte(d.code(), "0".repeat(64)).block()).isFalse();
        assertThatThrownBy(() -> verification.comparerEmpreinte(d.code(), "xyz").block())
                .isInstanceOf(Erreurs.RequeteInvalide.class);

        certification.alterer(d.id(), "Quelqu'un d'autre");
        assertThat(verification.verifier(d.code()).block().integre()).isFalse();
        assertThatThrownBy(() -> verification.verifier("AAAA-BBBB").block())
                .isInstanceOf(Erreurs.RessourceIntrouvable.class);
        assertThatThrownBy(() -> verification.verifier("A".repeat(20)).block())
                .isInstanceOf(Erreurs.RessourceIntrouvable.class);
    }

    @Test
    void listesEtNotificationDuTitulaire() {
        regleComplete();
        DocumentCertification d = attestation("etudiant1");
        attestation("etudiant2");
        admin(certifier.revoquer(d.id(), "Erreur de saisie"));

        assertThat(admin(certifier.documents(new FiltreDocuments(EtatDocument.REVOQUE, null, null, null),
                PageDemandee.de(null, null))).elements()).extracting(DocumentCertification::id).containsExactly(d.id());
        assertThat(admin(certifier.documents(null, PageDemandee.de(null, null))).total()).isEqualTo(2);
        assertThat(connecte(certifier.mesDocuments(PageDemandee.de(null, null)), "etudiant2").block().total())
                .isEqualTo(1);

        suivi.documentEmis(certification.tous().get(1).id()).block();
        assertThat(notifications.envoyees).containsExactly("etudiant2:DOCUMENT_DELIVRE");
        assertThat(notifications.corps.get(0)).contains(CodeDocument.lisible(certification.tous().get(1).code()))
                .contains("/verifier/" + certification.tous().get(1).code());
    }

    @Test
    void unDocumentDelivreAvecLAncienGabaritResteIntact() {
        regleComplete();
        progression.terminer("etudiant1");
        DocumentCertification d = admin(certifier.emettre(cours, new EmissionCommande(TypeDocument.ATTESTATION_SUIVI,
                "etudiant1", "Awa Ndiaye")));
        DocumentCertification ancien = new DocumentCertification(UUID.randomUUID(), "A".repeat(20), d.type(),
                d.coursId(), d.numero(), d.formationTitre(), d.institutionId(), "etudiant2", "Paul Essomba", null,
                null, d.etatEmetteur(), d.emisLe(), d.emisPar(), d.etat(), null, null, null, "", 0L, 1);
        String empreinte = DocumentPdf.empreinte(DocumentPdf.generer(ancien));
        certification.insererDocument(ancien.avecEmpreinte(empreinte)).block();

        assertThat(d.gabarit()).isEqualTo(2);
        assertThat(verification.verifier(ancien.code()).block().integre()).isTrue();
        assertThat(verification.comparerEmpreinte(ancien.code(), empreinte).block()).isTrue();
        assertThat(verification.verifier(d.code()).block().integre()).isTrue();
    }

    @Test
    void lePdfEstReproductibleEtEchappeLesCaracteresSpeciaux() {
        regleComplete();
        progression.terminer("etudiant1");
        DocumentCertification d = admin(certifier.emettre(cours, new EmissionCommande(TypeDocument.ATTESTATION_SUIVI,
                "etudiant1", "Zoé (dite \\ « Zo ») 😀")));

        byte[] premier = DocumentPdf.generer(d);
        assertThat(DocumentPdf.generer(d)).isEqualTo(premier);
        String texte = new String(premier, StandardCharsets.ISO_8859_1);
        assertThat(texte).contains("\\(dite \\\\").contains("%%EOF");
    }

    // ------------------------------------------------------------------ unités pour M8

    @Test
    void lesUnitesPubliéesSontConnuesDesAutresModules() {
        UnitesService unites = new UnitesService(depot);
        UUID unite = depot.derniereVersion(cours).block().sections().get(0).unites().get(0).id();
        UUID brouillon = coursPublicComplet("auteur1");
        UUID uniteBrouillon = depot.derniereVersion(brouillon).block().sections().get(0).unites().get(0).id();

        var u = unites.trouverUnite(unite).block();
        assertThat(u.coursId()).isEqualTo(cours);
        assertThat(u.institutionId()).isEqualTo(institutionA);
        assertThat(u.auteurId()).isEqualTo("formateur1");
        assertThat(unites.trouverUnite(uniteBrouillon).block()).isNull();
    }

    // ------------------------------------------------------------------ doublures

    /** Progression simulée : un apprenant « terminé » a fini toutes les unités. */
    private static final class FausseProgression implements ProgressionPort {

        private final Set<String> termines = new HashSet<>();

        void terminer(String apprenant) {
            termines.add(apprenant);
        }

        @Override
        public Mono<Boolean> aTermine(String apprenantId, UUID coursId, Set<UUID> obligatoires, Set<UUID> unites) {
            return Mono.just(termines.contains(apprenantId));
        }
    }

    static final class FaussesNotifications implements NotificationsPort {

        final List<String> envoyees = new ArrayList<>();
        final List<String> corps = new ArrayList<>();

        @Override
        public Mono<Void> notifier(String destinataireId, UUID institutionId, Sujet sujet, String titre, String c) {
            envoyees.add(destinataireId + ":" + sujet);
            corps.add(c);
            return Mono.empty();
        }
    }
}
