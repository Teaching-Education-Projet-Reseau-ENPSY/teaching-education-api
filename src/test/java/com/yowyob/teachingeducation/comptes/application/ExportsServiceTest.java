package com.yowyob.teachingeducation.comptes.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.yowyob.teachingeducation.comptes.ComptesProperties;
import com.yowyob.teachingeducation.comptes.application.port.in.ExporterDonneesUseCase.Lien;
import com.yowyob.teachingeducation.comptes.application.port.out.ArchivesExportPort;
import com.yowyob.teachingeducation.comptes.application.port.out.ExportRepositoryPort;
import com.yowyob.teachingeducation.comptes.application.port.out.SectionExportDonnees;
import com.yowyob.teachingeducation.comptes.application.service.ExportsService;
import com.yowyob.teachingeducation.comptes.domain.Consentement;
import com.yowyob.teachingeducation.comptes.domain.DocumentConsentement;
import com.yowyob.teachingeducation.comptes.domain.ExportDonnees;
import com.yowyob.teachingeducation.comptes.domain.Horodatage;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import com.yowyob.teachingeducation.shared.web.ErreurApplication;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.springframework.util.unit.DataSize;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import reactor.test.StepVerifier;
import tools.jackson.databind.json.JsonMapper;

/** Règles de l'export des données (CU02, étapes 3-4), avec des ports en mémoire. */
class ExportsServiceTest {

    private final FauxExports exports = new FauxExports();
    private final FaussesArchives archives = new FaussesArchives();
    private final DonneesPersonnellesServiceTest.FaussesAutorisations autorisations =
            new DonneesPersonnellesServiceTest.FaussesAutorisations();
    private final List<String> notifiees = new CopyOnWriteArrayList<>();
    private final List<SectionExportDonnees> sections = new ArrayList<>();
    private final DonneesPersonnellesServiceTest.FauxDepot consentements = new DonneesPersonnellesServiceTest.FauxDepot();
    private boolean notificationEnPanne;
    private DataSize tailleMax = DataSize.ofMegabytes(10);

    /** Production exécutée tout de suite : l'archive est prête quand demander() rend la main. */
    private ExportsService service() {
        return new ExportsService(new ContexteRequete(autorisations), autorisations, exports, archives,
                consentements,
                u -> notificationEnPanne ? Mono.error(new IllegalStateException("panne")) : Mono.fromRunnable(() -> notifiees.add(u)),
                sections, JsonMapper.builder().build(),
                new ComptesProperties.Exports(Duration.ofDays(7), Duration.ofMinutes(30), "", tailleMax), Schedulers.immediate());
    }

    private static <T> Mono<T> en(String utilisateur, Mono<T> appel) {
        Jwt jwt = Jwt.withTokenValue("jeton").header("alg", "none").subject(utilisateur)
                .claim("email", utilisateur + "@exemple.cm").claim("preferredUsername", utilisateur).build();
        return appel.contextWrite(ReactiveSecurityContextHolder.withAuthentication(new JwtAuthenticationToken(jwt, List.of())));
    }

    private static void codeAttendu(Mono<?> appel, int statut, String code) {
        StepVerifier.create(appel).expectErrorSatisfies(e -> {
            assertThat(((ErreurApplication) e).statut().value()).isEqualTo(statut);
            assertThat(((ErreurApplication) e).code()).isEqualTo(code);
        }).verify();
    }

    @Test
    void laDemandeProduitLArchivePuisPrevientLUtilisateur() {
        ExportDonnees demande = en("u1", service().demander()).block();

        assertThat(demande.etat()).isEqualTo(ExportDonnees.Etat.EN_PREPARATION);
        ExportDonnees suivi = en("u1", service().consulter(demande.id())).block();
        assertThat(suivi.etat()).isEqualTo(ExportDonnees.Etat.PRET);
        assertThat(suivi.tailleOctets()).isEqualTo(archives.contenus.get(demande.id()).length);
        assertThat(suivi.disponibleJusquAu()).isEqualTo(suivi.pretLe().plus(Duration.ofDays(7)));
        assertThat(notifiees).containsExactly("u1");

        Lien lien = en("u1", service().lien(demande.id())).block();
        assertThat(lien.url().toString()).startsWith("/archives/" + demande.id());
        assertThat(lien.expireLe()).isBefore(Instant.now().plus(Duration.ofMinutes(15)).plusSeconds(1));
    }

    @Test
    void uneSecondeDemandePendantLaPreparationEstRefusee() {
        exports.inserer(ExportDonnees.demande("u1", Horodatage.maintenant())).block();

        codeAttendu(en("u1", service().demander()), 409, "EXPORT_EN_COURS");
        assertThat(exports.lignes).hasSize(1);
    }

    @Test
    void uneNouvelleDemandeEstPossibleUneFoisLaPrecedentePrete() {
        en("u1", service().demander()).block();
        en("u1", service().demander()).block();

        assertThat(en("u1", service().lister(PageDemandee.de(0, 20))).block().total()).isEqualTo(2);
    }

    @Test
    void uneNouvelleDemandeExpireLesExportsPretsPrecedentsEtSupprimeLeurArchive() {
        ExportDonnees premier = en("u1", service().demander()).block();
        ExportDonnees autre = en("u2", service().demander()).block();
        assertThat(archives.contenus).containsKey(premier.id());

        ExportDonnees second = en("u1", service().demander()).block();

        assertThat(exports.lignes.get(premier.id()).etat()).isEqualTo(ExportDonnees.Etat.EXPIRE);
        assertThat(archives.contenus).doesNotContainKey(premier.id()).containsKeys(second.id(), autre.id());
        assertThat(exports.lignes.get(second.id()).etat()).isEqualTo(ExportDonnees.Etat.PRET);
        codeAttendu(en("u1", service().lien(premier.id())), 410, "EXPORT_EXPIRE");
    }

    @Test
    void uneArchiveTropGrandePasseLExportAEchecSansRienRanger() {
        tailleMax = DataSize.ofBytes(100);

        ExportDonnees demande = en("u1", service().demander()).block();

        assertThat(exports.lignes.get(demande.id()).etat()).isEqualTo(ExportDonnees.Etat.ECHEC);
        assertThat(archives.contenus).isEmpty();
        assertThat(notifiees).isEmpty();
    }

    @Test
    void lArchiveContientToutLHistoriqueDesConsentementsAuDelaDUnePage() throws IOException {
        for (int i = 0; i < 2 * PageDemandee.TAILLE_MAX + 30; i++) {
            consentements.lignes.add(Consentement.nouveau("u1", DocumentConsentement.POLITIQUE_CONFIDENTIALITE, "v" + i));
        }
        consentements.lignes.add(Consentement.nouveau("u2", DocumentConsentement.POLITIQUE_CONFIDENTIALITE, "autre"));

        ExportDonnees demande = en("u1", service().demander()).block();

        String json = fichier(archives.contenus.get(demande.id()), "consentements.json");
        assertThat(json.split("\"version\"", -1)).hasSize(2 * PageDemandee.TAILLE_MAX + 30 + 1);
        assertThat(json).doesNotContain("\"autre\"");
    }

    @Test
    void leNettoyageContinueTantQueLesLotsSontPleins() {
        for (int i = 0; i < 250; i++) {
            ExportDonnees echu = new ExportDonnees(UUID.randomUUID(), "u" + i, ExportDonnees.Etat.PRET,
                    Instant.now().minus(Duration.ofDays(8)), Instant.now().minus(Duration.ofDays(8)),
                    Instant.now().minusSeconds(1), 10L);
            exports.lignes.put(echu.id(), echu);
            archives.contenus.put(echu.id(), new byte[10]);
        }

        assertThat(service().nettoyer().block()).isEqualTo(250);

        assertThat(exports.lignes.values()).allMatch(e -> e.etat() == ExportDonnees.Etat.EXPIRE);
        assertThat(archives.contenus).isEmpty();
    }

    @Test
    void unLotQuiNePeutPasEtreTraiteArreteLeNettoyageSansBoucler() {
        for (int i = 0; i < 150; i++) {
            ExportDonnees echu = new ExportDonnees(UUID.randomUUID(), "u" + i, ExportDonnees.Etat.PRET,
                    Instant.now().minus(Duration.ofDays(8)), Instant.now().minus(Duration.ofDays(8)),
                    Instant.now().minusSeconds(1), 10L);
            exports.lignes.put(echu.id(), echu);
        }
        archives.enPanne = true;

        assertThat(service().nettoyer().block()).isZero();
        assertThat(exports.lotsLus).isEqualTo(1);
    }

    private static String fichier(byte[] zip, String nom) throws IOException {
        try (ZipInputStream entree = new ZipInputStream(new ByteArrayInputStream(zip), StandardCharsets.UTF_8)) {
            for (ZipEntry e; (e = entree.getNextEntry()) != null; ) {
                if (e.getName().equals(nom)) {
                    return new String(entree.readAllBytes(), StandardCharsets.UTF_8);
                }
            }
        }
        throw new AssertionError("Fichier absent de l'archive : " + nom);
    }

    @Test
    void unCompteCampusRecoit403() {
        autorisations.membres.add("u1");

        codeAttendu(en("u1", service().demander()), 403, "COMPTE_CAMPUS");
        codeAttendu(en("u1", service().lister(PageDemandee.de(0, 20))), 403, "COMPTE_CAMPUS");
    }

    @Test
    void lExportDUnAutreUtilisateurEstIntrouvable() {
        ExportDonnees demande = en("u1", service().demander()).block();

        codeAttendu(en("u2", service().consulter(demande.id())), 404, "RESSOURCE_INTROUVABLE");
        codeAttendu(en("u2", service().lien(demande.id())), 404, "RESSOURCE_INTROUVABLE");
        assertThat(en("u2", service().lister(PageDemandee.de(0, 20))).block().total()).isZero();
    }

    @Test
    void leLienEstRefuseTantQueLArchiveNEstPasPrete() {
        ExportDonnees enCours = ExportDonnees.demande("u1", Horodatage.maintenant());
        exports.inserer(enCours).block();

        codeAttendu(en("u1", service().lien(enCours.id())), 409, "EXPORT_NON_PRET");
    }

    @Test
    void uneProductionEnEchecPasseLExportAEchec() {
        sections.add(section("achats", Mono.error(new IllegalStateException("module en panne"))));

        ExportDonnees demande = en("u1", service().demander()).block();

        assertThat(exports.lignes.get(demande.id()).etat()).isEqualTo(ExportDonnees.Etat.ECHEC);
        assertThat(archives.contenus).isEmpty();
        assertThat(notifiees).isEmpty();
        codeAttendu(en("u1", service().lien(demande.id())), 409, "EXPORT_ECHEC");
        en("u1", service().demander()).block(); // redemander est possible
    }

    @Test
    void uneNotificationEnPanneNEmpechePasLExport() {
        notificationEnPanne = true;

        ExportDonnees demande = en("u1", service().demander()).block();

        assertThat(exports.lignes.get(demande.id()).etat()).isEqualTo(ExportDonnees.Etat.PRET);
    }

    @Test
    void uneArchiveEchueEstPresenteeExpireeEtSonLienDonne410() {
        ExportDonnees echu = new ExportDonnees(UUID.randomUUID(), "u1", ExportDonnees.Etat.PRET,
                Instant.now().minus(Duration.ofDays(8)), Instant.now().minus(Duration.ofDays(8)),
                Instant.now().minusSeconds(1), 10L);
        exports.lignes.put(echu.id(), echu);

        assertThat(en("u1", service().consulter(echu.id())).block().etat()).isEqualTo(ExportDonnees.Etat.EXPIRE);
        codeAttendu(en("u1", service().lien(echu.id())), 410, "EXPORT_EXPIRE");
    }

    @Test
    void leNettoyageSupprimeLesArchivesEchuesEtMetEnEchecLesPreparationsInterrompues() {
        ExportDonnees echu = new ExportDonnees(UUID.randomUUID(), "u1", ExportDonnees.Etat.PRET,
                Instant.now().minus(Duration.ofDays(8)), Instant.now().minus(Duration.ofDays(8)),
                Instant.now().minusSeconds(1), 10L);
        exports.lignes.put(echu.id(), echu);
        archives.contenus.put(echu.id(), new byte[10]);
        ExportDonnees interrompu = ExportDonnees.demande("u2", Instant.now().minus(Duration.ofHours(1)));
        exports.lignes.put(interrompu.id(), interrompu);
        ExportDonnees recent = ExportDonnees.demande("u3", Horodatage.maintenant());
        exports.lignes.put(recent.id(), recent);

        assertThat(service().nettoyer().block()).isEqualTo(2);

        assertThat(exports.lignes.get(echu.id()).etat()).isEqualTo(ExportDonnees.Etat.EXPIRE);
        assertThat(archives.contenus).doesNotContainKey(echu.id());
        assertThat(exports.lignes.get(interrompu.id()).etat()).isEqualTo(ExportDonnees.Etat.ECHEC);
        assertThat(exports.lignes.get(recent.id()).etat()).isEqualTo(ExportDonnees.Etat.EN_PREPARATION);
    }

    @Test
    void laPurgeSupprimeToutesLesArchivesDeLUtilisateurSeulement() {
        ExportDonnees mien = en("u1", service().demander()).block();
        ExportDonnees autre = en("u2", service().demander()).block();

        assertThat(service().purger("u1").block()).isEqualTo(1);

        assertThat(exports.lignes.get(mien.id()).etat()).isEqualTo(ExportDonnees.Etat.EXPIRE);
        assertThat(archives.contenus).doesNotContainKey(mien.id()).containsKey(autre.id());
    }

    private static SectionExportDonnees section(String nom, Mono<Object> donnees) {
        return new SectionExportDonnees() {
            @Override
            public String nom() {
                return nom;
            }

            @Override
            public Mono<Object> donnees(String utilisateurId) {
                return donnees;
            }
        };
    }

    static class FauxExports implements ExportRepositoryPort {
        final Map<UUID, ExportDonnees> lignes = new ConcurrentHashMap<>();
        int lotsLus;

        private Flux<ExportDonnees> de(String utilisateurId) {
            return Flux.fromIterable(lignes.values()).filter(e -> e.utilisateurId().equals(utilisateurId))
                    .sort(Comparator.comparing(ExportDonnees::demandeLe).reversed());
        }

        private Mono<Boolean> changer(UUID id, ExportDonnees.Etat attendu, boolean egal, ExportDonnees.Etat nouvel) {
            return Mono.fromSupplier(() -> {
                ExportDonnees e = lignes.get(id);
                if (e == null || (e.etat() == attendu) != egal) {
                    return false;
                }
                lignes.put(id, new ExportDonnees(e.id(), e.utilisateurId(), nouvel, e.demandeLe(), e.pretLe(),
                        e.disponibleJusquAu(), e.tailleOctets()));
                return true;
            });
        }

        @Override
        public synchronized Mono<Boolean> inserer(ExportDonnees e) {
            boolean enCours = lignes.values().stream().anyMatch(l -> l.utilisateurId().equals(e.utilisateurId())
                    && l.etat() == ExportDonnees.Etat.EN_PREPARATION);
            if (!enCours) {
                lignes.put(e.id(), e);
            }
            return Mono.just(!enCours);
        }

        @Override
        public Mono<ExportDonnees> trouver(UUID exportId, String utilisateurId) {
            return Mono.justOrEmpty(lignes.get(exportId)).filter(e -> e.utilisateurId().equals(utilisateurId));
        }

        @Override
        public Flux<ExportDonnees> page(String utilisateurId, PageDemandee page) {
            return de(utilisateurId).skip(page.decalage()).take(page.taille());
        }

        @Override
        public Mono<Long> compter(String utilisateurId) {
            return de(utilisateurId).count();
        }

        @Override
        public Mono<Boolean> marquerPret(ExportDonnees pret) {
            return Mono.fromSupplier(() -> {
                ExportDonnees e = lignes.get(pret.id());
                if (e == null || e.etat() != ExportDonnees.Etat.EN_PREPARATION) {
                    return false;
                }
                lignes.put(pret.id(), pret);
                return true;
            });
        }

        @Override
        public Mono<Boolean> marquerEchec(UUID exportId) {
            return changer(exportId, ExportDonnees.Etat.EN_PREPARATION, true, ExportDonnees.Etat.ECHEC);
        }

        @Override
        public Mono<Boolean> marquerExpire(UUID exportId) {
            return changer(exportId, ExportDonnees.Etat.EXPIRE, false, ExportDonnees.Etat.EXPIRE);
        }

        @Override
        public Flux<UUID> echus(Instant maintenant, int lot) {
            lotsLus++;
            return Flux.fromIterable(lignes.values())
                    .filter(e -> e.etat() == ExportDonnees.Etat.PRET && !e.disponibleJusquAu().isAfter(maintenant))
                    .map(ExportDonnees::id).take(lot);
        }

        @Override
        public Flux<UUID> preparationsInterrompues(Instant avant, int lot) {
            return Flux.fromIterable(lignes.values())
                    .filter(e -> e.etat() == ExportDonnees.Etat.EN_PREPARATION && e.demandeLe().isBefore(avant))
                    .map(ExportDonnees::id).take(lot);
        }

        @Override
        public Flux<UUID> prets(String utilisateurId) {
            return de(utilisateurId).filter(e -> e.etat() == ExportDonnees.Etat.PRET).map(ExportDonnees::id);
        }

        @Override
        public Flux<UUID> nonExpires(String utilisateurId) {
            return de(utilisateurId).filter(e -> e.etat() != ExportDonnees.Etat.EXPIRE).map(ExportDonnees::id);
        }
    }

    static class FaussesArchives implements ArchivesExportPort {
        final Map<UUID, byte[]> contenus = new ConcurrentHashMap<>();
        boolean enPanne;

        @Override
        public Mono<Void> ranger(UUID exportId, String utilisateurId, byte[] contenu) {
            return Mono.fromRunnable(() -> contenus.put(exportId, contenu));
        }

        @Override
        public Mono<Lien> lien(UUID exportId, Duration duree) {
            return Mono.just(new Lien(URI.create("/archives/" + exportId + "?signature=x"), Instant.now().plus(duree)));
        }

        @Override
        public Mono<Void> supprimer(UUID exportId) {
            return enPanne ? Mono.error(new IllegalStateException("stockage en panne"))
                    : Mono.fromRunnable(() -> contenus.remove(exportId));
        }
    }
}
