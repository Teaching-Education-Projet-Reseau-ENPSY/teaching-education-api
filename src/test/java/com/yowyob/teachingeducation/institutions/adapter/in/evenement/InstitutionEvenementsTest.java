package com.yowyob.teachingeducation.institutions.adapter.in.evenement;

import static org.assertj.core.api.Assertions.assertThat;

import com.yowyob.teachingeducation.institutions.application.port.out.InstitutionRepositoryPort;
import com.yowyob.teachingeducation.institutions.application.port.out.KycKernelPort;
import com.yowyob.teachingeducation.institutions.application.port.out.OrganisationKernelPort;
import com.yowyob.teachingeducation.institutions.domain.EtatInstitution;
import com.yowyob.teachingeducation.institutions.domain.Institution;
import com.yowyob.teachingeducation.institutions.domain.TransitionInstitution;
import com.yowyob.teachingeducation.institutions.domain.TypeInstitution;
import com.yowyob.teachingeducation.kernel.KernelAppel;
import com.yowyob.teachingeducation.kernel.KernelClientProperties;
import com.yowyob.teachingeducation.plateforme.application.port.in.NotifierUseCase;
import com.yowyob.teachingeducation.plateforme.domain.EtatEnvoi;
import com.yowyob.teachingeducation.plateforme.domain.ModeleNotification;
import com.yowyob.teachingeducation.plateforme.domain.NotificationMetier;
import com.yowyob.teachingeducation.plateforme.domain.TicketTempsReel;
import com.yowyob.teachingeducation.shared.autorisation.application.port.out.AutorisationRepositoryPort;
import com.yowyob.teachingeducation.shared.autorisation.application.service.AutorisationService;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.autorisation.domain.RolePlateforme;
import com.yowyob.teachingeducation.shared.evenement.EvenementRecu;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import java.lang.reflect.Constructor;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;
import tools.jackson.databind.json.JsonMapper;

class InstitutionEvenementsTest {

    private final JsonMapper json = JsonMapper.builder().build();

    @Test
    void synchroniseurKernelCreeOrganisationEtRepercuteLesEtats() throws Exception {
        Map<UUID, Institution> base = new ConcurrentHashMap<>();
        Institution inst = Institution.inscrire(
                "ISL", "Cameroun", "ISL-DLA", TypeInstitution.ECOLE,
                "Pr A", "dir@isl.cm", "cni-1", List.of("arrete.pdf"), true, "admin-isl");
        base.put(inst.id(), inst);

        InstitutionRepositoryPort depot = depotEnMemoire(base);
        List<String> appels = new ArrayList<>();
        OrganisationKernelPort orgPort = new OrganisationKernelPort() {
            @Override
            public Mono<String> creerOrganisation(Institution i, KernelAppel appel) {
                appels.add("create:" + i.code());
                return Mono.just("org-k-1");
            }

            @Override
            public Mono<Void> approuver(String id) {
                appels.add("approve:" + id);
                return Mono.empty();
            }

            @Override
            public Mono<Void> refuser(String id, String motif) {
                appels.add("reject:" + id);
                return Mono.empty();
            }

            @Override
            public Mono<Void> suspendre(String id, String motif) {
                appels.add("suspend:" + id);
                return Mono.empty();
            }

            @Override
            public Mono<Void> retablir(String id) {
                appels.add("reopen:" + id);
                return Mono.empty();
            }

            @Override
            public Mono<Void> fermer(String id, String motif) {
                appels.add("close:" + id);
                return Mono.empty();
            }
        };
        KycKernelPort kycPort = (rep, ref, appel) -> Mono.just(true);

        SynchroniserKernelInstitution abonne = new SynchroniserKernelInstitution(
                depot, orgPort, kycPort, new KernelClientProperties("http://k", "c", "key", "tenant"));
        String payload = "{\"institutionId\":\"" + inst.id() + "\",\"motif\":\"test\"}";

        abonne.traiter(evenement("institutions.institution.soumise", inst.id(), payload)).block();
        assertThat(base.get(inst.id()).organisationKernelId()).isEqualTo("org-k-1");
        assertThat(base.get(inst.id()).kycVerifie()).isTrue();

        abonne.traiter(evenement("institutions.institution.verifiee", inst.id(), payload)).block();
        abonne.traiter(evenement("institutions.institution.suspendue", inst.id(), payload)).block();
        abonne.traiter(evenement("institutions.institution.retablie", inst.id(), payload)).block();
        abonne.traiter(evenement("institutions.institution.revoquee", inst.id(), payload)).block();

        assertThat(appels).containsExactly(
                "create:ISL-DLA",
                "approve:org-k-1",
                "suspend:org-k-1",
                "reopen:org-k-1",
                "close:org-k-1");
    }

    @Test
    void synchroniseurKernelNeMasquePasUnIdentifiantOrganisationManquant() throws Exception {
        Institution inst = Institution.inscrire(
                "ISL", "Cameroun", "ISL-DLA", TypeInstitution.ECOLE,
                "Pr A", "dir@isl.cm", "cni-1", List.of("arrete.pdf"), true, "admin-isl");
        OrganisationKernelPort organisations = new OrganisationKernelPort() {
            @Override
            public Mono<String> creerOrganisation(Institution institution, KernelAppel appel) {
                return Mono.empty();
            }

            @Override
            public Mono<Void> approuver(String id) { return Mono.empty(); }

            @Override
            public Mono<Void> refuser(String id, String motif) { return Mono.empty(); }

            @Override
            public Mono<Void> suspendre(String id, String motif) { return Mono.empty(); }

            @Override
            public Mono<Void> retablir(String id) { return Mono.empty(); }

            @Override
            public Mono<Void> fermer(String id, String motif) { return Mono.empty(); }
        };
        SynchroniserKernelInstitution abonne = new SynchroniserKernelInstitution(
                depotEnMemoire(new ConcurrentHashMap<>(Map.of(inst.id(), inst))),
                organisations,
                (representant, reference, appel) -> Mono.just(true),
                new KernelClientProperties("http://k", "c", "key", "tenant"));
        String payload = "{\"institutionId\":\"" + inst.id() + "\"}";

        StepVerifier.create(abonne.traiter(evenement("institutions.institution.soumise", inst.id(), payload)))
                .expectError(IllegalStateException.class)
                .verify();
    }

    @Test
    void synchroniseurKernelNeRemplacePasUneDecisionPrisePendantLAppelKernel() throws Exception {
        Map<UUID, Institution> base = new ConcurrentHashMap<>();
        Institution inst = Institution.inscrire(
                "ISL", "Cameroun", "ISL-DLA", TypeInstitution.ECOLE,
                "Pr A", "dir@isl.cm", "cni-1", List.of("arrete.pdf"), true, "admin-isl");
        base.put(inst.id(), inst);
        InstitutionRepositoryPort depot = depotEnMemoire(base);
        OrganisationKernelPort organisations = new OrganisationKernelPort() {
            @Override
            public Mono<String> creerOrganisation(Institution institution, KernelAppel appel) {
                base.compute(institution.id(), (id, actuelle) -> actuelle.accepter("plat-1"));
                return Mono.just("org-k-1");
            }

            @Override
            public Mono<Void> approuver(String id) { return Mono.empty(); }

            @Override
            public Mono<Void> refuser(String id, String motif) { return Mono.empty(); }

            @Override
            public Mono<Void> suspendre(String id, String motif) { return Mono.empty(); }

            @Override
            public Mono<Void> retablir(String id) { return Mono.empty(); }

            @Override
            public Mono<Void> fermer(String id, String motif) { return Mono.empty(); }
        };
        SynchroniserKernelInstitution abonne = new SynchroniserKernelInstitution(
                depot,
                organisations,
                (representant, reference, appel) -> Mono.just(true),
                new KernelClientProperties("http://k", "c", "key", "tenant"));

        abonne.traiter(evenement(
                "institutions.institution.soumise",
                inst.id(),
                "{\"institutionId\":\"" + inst.id() + "\"}")).block();

        assertThat(base.get(inst.id()).etat()).isEqualTo(EtatInstitution.VERIFIEE);
        assertThat(base.get(inst.id()).kycVerifie()).isTrue();
        assertThat(base.get(inst.id()).organisationKernelId()).isEqualTo("org-k-1");
    }

    @Test
    void synchroniseurKernelIgnoreLesEvenementsSansCle() throws Exception {
        Institution inst = Institution.inscrire(
                "ISL", "Cameroun", "ISL-DLA", TypeInstitution.ECOLE,
                "Pr A", "dir@isl.cm", "cni-1", List.of("arrete.pdf"), true, "admin-isl");
        List<String> appels = new ArrayList<>();
        OrganisationKernelPort organisations = new OrganisationKernelPort() {
            @Override
            public Mono<String> creerOrganisation(Institution institution, KernelAppel appel) {
                appels.add("create");
                return Mono.just("org-k-1");
            }

            @Override
            public Mono<Void> approuver(String id) { return Mono.empty(); }

            @Override
            public Mono<Void> refuser(String id, String motif) { return Mono.empty(); }

            @Override
            public Mono<Void> suspendre(String id, String motif) { return Mono.empty(); }

            @Override
            public Mono<Void> retablir(String id) { return Mono.empty(); }

            @Override
            public Mono<Void> fermer(String id, String motif) { return Mono.empty(); }
        };
        SynchroniserKernelInstitution abonne = new SynchroniserKernelInstitution(
                depotEnMemoire(new ConcurrentHashMap<>(Map.of(inst.id(), inst))),
                organisations,
                (representant, reference, appel) -> Mono.error(new AssertionError("KYC ne doit pas être appelé")),
                new KernelClientProperties("http://k", "c", "", "tenant"));

        StepVerifier.create(abonne.traiter(evenement(
                        "institutions.institution.soumise",
                        inst.id(),
                        "{\"institutionId\":\"" + inst.id() + "\"}")))
                .verifyComplete();

        assertThat(appels).isEmpty();
    }

    @Test
    void notificateurPrevientPlateformeALaSoumissionEtInstitutionAuxDecisions() throws Exception {
        Map<UUID, Institution> base = new ConcurrentHashMap<>();
        Institution inst = Institution.inscrire(
                "ISL", "Cameroun", "ISL-DLA", TypeInstitution.ECOLE,
                "Pr A", "dir@isl.cm", "cni-1", List.of("arrete.pdf"), true, "admin-isl");
        base.put(inst.id(), inst);

        AutorisationService autorisations = new AutorisationService(new FauxDepotAuth());
        autorisations.attribuerPlateforme("plat-1", RolePlateforme.ADMINISTRATEUR).block();
        autorisations.attribuer(inst.id(), "admin-isl", RoleCampus.ADMINISTRATEUR).block();

        List<NotifierUseCase.EnvoyerNotificationCommande> envoyees = new CopyOnWriteArrayList<>();
        NotifierUseCase notifier = new NotifierUseCase() {
            @Override
            public Mono<NotificationMetier> envoyer(EnvoyerNotificationCommande commande) {
                envoyees.add(commande);
                return Mono.just(new NotificationMetier(UUID.randomUUID(), commande.destinataireId(),
                        commande.institutionId(), commande.modele(), commande.titre(), commande.corps(),
                        null, true, true, false, Instant.now(), EtatEnvoi.ENVOYEE, 1, null, null));
            }

            @Override
            public Mono<NotificationMetier> envoyerParAdministration(EnvoyerNotificationCommande commande) {
                return envoyer(commande);
            }

            @Override
            public Mono<PageReponse<NotificationMetier>> boite(PageDemandee page) {
                return Mono.empty();
            }

            @Override
            public Mono<NotificationMetier> marquerLue(UUID notificationId) {
                return Mono.empty();
            }

            @Override
            public Mono<TicketTempsReel> ticketTempsReel() {
                return Mono.empty();
            }

            @Override
            public Mono<Long> relancerEnAttente() {
                return Mono.just(0L);
            }

            @Override
            public Flux<com.yowyob.teachingeducation.plateforme.application.port.out.PreferenceNotificationPort.Preference> preferences() {
                return Flux.empty();
            }

            @Override
            public Mono<Void> enregistrerPreference(ModeleNotification modele, boolean emailActif) {
                return Mono.empty();
            }
        };

        NotifierActeursInstitution abonne = new NotifierActeursInstitution(depotEnMemoire(base), autorisations, notifier);
        String payload = "{\"institutionId\":\"" + inst.id() + "\",\"motif\":\"ok\"}";

        abonne.traiter(evenement("institutions.institution.soumise", inst.id(), payload)).block();
        abonne.traiter(evenement("institutions.institution.verifiee", inst.id(), payload)).block();

        assertThat(envoyees).hasSize(2);
        assertThat(envoyees.get(0).destinataireId()).isEqualTo("plat-1");
        assertThat(envoyees.get(0).modele()).isEqualTo(ModeleNotification.INSTITUTION_A_VERIFIER);
        assertThat(envoyees.get(1).destinataireId()).isEqualTo("admin-isl");
        assertThat(envoyees.get(1).modele()).isEqualTo(ModeleNotification.INSTITUTION_VERIFIEE);
    }

    @Test
    void deuxSynchronisationsSimultaneesNeCreentQuUneSeuleOrganisationKernel() throws Exception {
        Institution inst = Institution.inscrire(
                "ENSPY", "Cameroun", "enspy", TypeInstitution.UNIVERSITE,
                "Pr B", "contact@enspy.cm", "rep-1", List.of("arrete.pdf"), true, "admin-enspy");
        Map<UUID, Institution> base = new ConcurrentHashMap<>();
        base.put(inst.id(), inst);

        List<String> appels = new CopyOnWriteArrayList<>();
        OrganisationKernelPort orgs = new OrganisationKernelPort() {
            @Override
            public Mono<String> creerOrganisation(Institution i, KernelAppel a) {
                appels.add("creer");
                return Mono.delay(java.time.Duration.ofMillis(50)).thenReturn("org-unique");
            }

            @Override
            public Mono<Void> approuver(String id) {
                appels.add("approuver:" + id);
                return Mono.empty();
            }

            @Override
            public Mono<Void> refuser(String id, String m) {
                return Mono.empty();
            }

            @Override
            public Mono<Void> suspendre(String id, String m) {
                return Mono.empty();
            }

            @Override
            public Mono<Void> retablir(String id) {
                return Mono.empty();
            }

            @Override
            public Mono<Void> fermer(String id, String m) {
                return Mono.empty();
            }
        };
        KycKernelPort kyc = (rep, ref, a) -> Mono.just(true);
        SynchroniserKernelInstitution synchro = new SynchroniserKernelInstitution(
                depotEnMemoire(base), orgs, kyc, new KernelClientProperties("http://k", "c", "cle-ok", "t"));

        String payload = "{\"institutionId\":\"" + inst.id() + "\"}";
        Mono.when(
                synchro.traiter(evenement("institutions.institution.soumise", inst.id(), payload)),
                synchro.traiter(evenement("institutions.institution.verifiee", inst.id(), payload)))
                .block();

        assertThat(appels.stream().filter("creer"::equals).count()).isEqualTo(1);
        assertThat(base.get(inst.id()).organisationKernelId()).isEqualTo("org-unique");
    }

    @Test
    void resynchroniserManquantesApprouveAvantSuspendreOuFermer() {
        Institution sansKernel = Institution.inscrire(
                "Inst Susp", "Cameroun", "susp", TypeInstitution.ECOLE,
                "Pr C", "s@s.cm", "rep-1", List.of("arrete.pdf"), true, "admin-s")
                .accepter("plat-1")
                .suspendre("plat-1", "Impayé");

        Map<UUID, Institution> base = new ConcurrentHashMap<>();
        base.put(sansKernel.id(), sansKernel);

        List<String> appels = new CopyOnWriteArrayList<>();
        OrganisationKernelPort orgs = new OrganisationKernelPort() {
            @Override
            public Mono<String> creerOrganisation(Institution i, KernelAppel a) {
                appels.add("creer");
                return Mono.just("org-resync");
            }

            @Override
            public Mono<Void> approuver(String id) {
                appels.add("approuver:" + id);
                return Mono.empty();
            }

            @Override
            public Mono<Void> refuser(String id, String m) {
                return Mono.empty();
            }

            @Override
            public Mono<Void> suspendre(String id, String m) {
                appels.add("suspendre:" + id);
                return Mono.empty();
            }

            @Override
            public Mono<Void> retablir(String id) {
                return Mono.empty();
            }

            @Override
            public Mono<Void> fermer(String id, String m) {
                return Mono.empty();
            }
        };
        KycKernelPort kyc = (rep, ref, a) -> Mono.just(true);
        SynchroniserKernelInstitution synchro = new SynchroniserKernelInstitution(
                depotEnMemoire(base), orgs, kyc, new KernelClientProperties("http://k", "c", "cle-ok", "t"));

        synchro.resynchroniserManquantes().block();

        assertThat(appels).containsExactly("creer", "approuver:org-resync", "suspendre:org-resync");
        assertThat(base.get(sansKernel.id()).organisationKernelId()).isEqualTo("org-resync");
    }

    private EvenementRecu evenement(String type, UUID institutionId, String chargeJson) throws Exception {
        Constructor<EvenementRecu> ctor = EvenementRecu.class.getDeclaredConstructor(
                UUID.class, String.class, String.class, UUID.class, String.class, Instant.class, JsonMapper.class);
        ctor.setAccessible(true);
        return ctor.newInstance(UUID.randomUUID(), type, "cle:" + type, institutionId, chargeJson, Instant.now(), json);
    }

    private static InstitutionRepositoryPort depotEnMemoire(Map<UUID, Institution> base) {
        return new InstitutionRepositoryPort() {
            @Override
            public Flux<Institution> sansOrganisationKernel() {
                return Flux.fromIterable(base.values())
                        .filter(i -> i.organisationKernelId() == null || i.organisationKernelId().isBlank());
            }

            @Override
            public Mono<Institution> creer(Institution institution) {
                base.put(institution.id(), institution);
                return Mono.just(institution);
            }

            @Override
            public Mono<Institution> mettreAJour(Institution institution) {
                base.put(institution.id(), institution);
                return Mono.just(institution);
            }

            @Override
            public Mono<Institution> mettreAJourSiEtat(
                    Institution institution, EtatInstitution etatLu, Instant modifieeLeLue) {
                return Mono.justOrEmpty(base.computeIfPresent(institution.id(), (id, actuelle) ->
                                actuelle.etat() == etatLu && actuelle.modifieeLe().equals(modifieeLeLue)
                                        ? institution
                                        : actuelle))
                        .filter(enregistree -> enregistree == institution)
                        .switchIfEmpty(Mono.error(new IllegalStateException("ETAT_MODIFIE")));
            }

            @Override
            public Mono<Void> lierOrganisationKernelSiAbsente(UUID institutionId, String organisationKernelId) {
                base.computeIfPresent(institutionId, (id, actuelle) ->
                        actuelle.organisationKernelId() == null
                                ? actuelle.avecOrganisationKernel(organisationKernelId)
                                : actuelle);
                return Mono.empty();
            }

            @Override
            public Mono<Void> marquerKycVerifie(UUID institutionId) {
                base.computeIfPresent(institutionId, (id, actuelle) -> actuelle.marquerKycVerifie());
                return Mono.empty();
            }

            @Override
            public Mono<Institution> trouver(UUID institutionId) {
                return Mono.justOrEmpty(base.get(institutionId));
            }

            @Override
            public Mono<Boolean> existeParEmail(String emailInstitutionnel) {
                return Mono.just(false);
            }

            @Override
            public Mono<Boolean> existeParCode(String code) {
                return Mono.just(false);
            }

            @Override
            public Flux<Institution> fileEnAttente(PageDemandee page) {
                return Flux.empty();
            }

            @Override
            public Mono<Long> compterFileEnAttente() {
                return Mono.just(0L);
            }

            @Override
            public Flux<Institution> pageParEtat(EtatInstitution etat, PageDemandee page) {
                return Flux.empty();
            }

            @Override
            public Mono<Long> compterParEtat(EtatInstitution etat) {
                return Mono.just(0L);
            }

            @Override
            public Mono<Void> enregistrerTransition(TransitionInstitution transition) {
                return Mono.empty();
            }

            @Override
            public Flux<TransitionInstitution> historique(UUID institutionId) {
                return Flux.empty();
            }
        };
    }

    static class FauxDepotAuth implements AutorisationRepositoryPort {
        record Ligne(UUID institutionId, String utilisateurId, RoleCampus role) {
        }

        record LignePlateforme(String utilisateurId, RolePlateforme role) {
        }

        final Set<Ligne> campus = ConcurrentHashMap.newKeySet();
        final Set<LignePlateforme> plateforme = ConcurrentHashMap.newKeySet();

        @Override
        public Flux<RoleCampus> rolesCampus(String u, UUID i) {
            return Flux.fromIterable(campus).filter(l -> l.utilisateurId().equals(u) && l.institutionId().equals(i)).map(Ligne::role);
        }

        @Override
        public Flux<RoleDansInstitution> rolesCampusDe(String u) {
            return Flux.empty();
        }

        @Override
        public Mono<Boolean> existe(UUID i, String u, RoleCampus r) {
            return Mono.just(campus.contains(new Ligne(i, u, r)));
        }

        @Override
        public Mono<Void> ajouter(UUID i, String u, RoleCampus r) {
            return Mono.fromRunnable(() -> campus.add(new Ligne(i, u, r)));
        }

        @Override
        public Mono<Void> supprimer(UUID i, String u, RoleCampus r) {
            return Mono.fromRunnable(() -> campus.remove(new Ligne(i, u, r)));
        }

        @Override
        public Mono<Long> compter(UUID i, RoleCampus r) {
            return Flux.fromIterable(campus).filter(l -> l.institutionId().equals(i) && l.role() == r).count();
        }

        @Override
        public Flux<String> utilisateursAyant(UUID i, RoleCampus r) {
            return Flux.fromIterable(campus).filter(l -> l.institutionId().equals(i) && l.role() == r).map(Ligne::utilisateurId);
        }

        @Override
        public Flux<RolePlateforme> rolesPlateforme(String u) {
            return Flux.fromIterable(plateforme).filter(l -> l.utilisateurId().equals(u)).map(LignePlateforme::role);
        }

        @Override
        public Flux<String> utilisateursPlateforme(RolePlateforme r) {
            return Flux.fromIterable(plateforme).filter(l -> l.role() == r).map(LignePlateforme::utilisateurId);
        }

        @Override
        public Mono<Boolean> existePlateforme(String u, RolePlateforme r) {
            return Mono.just(plateforme.contains(new LignePlateforme(u, r)));
        }

        @Override
        public Mono<Void> ajouterPlateforme(String u, RolePlateforme r) {
            return Mono.fromRunnable(() -> plateforme.add(new LignePlateforme(u, r)));
        }

        @Override
        public Mono<Void> supprimerPlateforme(String u, RolePlateforme r) {
            return Mono.fromRunnable(() -> plateforme.remove(new LignePlateforme(u, r)));
        }
    }
}
