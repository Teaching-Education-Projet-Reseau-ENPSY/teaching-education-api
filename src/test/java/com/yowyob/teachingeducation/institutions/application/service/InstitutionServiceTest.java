package com.yowyob.teachingeducation.institutions.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.yowyob.teachingeducation.institutions.application.port.in.InscrireInstitutionUseCase.CompleterDossierCommande;
import com.yowyob.teachingeducation.institutions.application.port.in.InscrireInstitutionUseCase.InscrireInstitutionCommande;
import com.yowyob.teachingeducation.institutions.application.port.out.InstitutionRepositoryPort;
import com.yowyob.teachingeducation.institutions.application.port.out.KycKernelPort;
import com.yowyob.teachingeducation.institutions.application.port.out.OrganisationKernelPort;
import com.yowyob.teachingeducation.institutions.domain.DecisionVerification;
import com.yowyob.teachingeducation.institutions.domain.EtatInstitution;
import com.yowyob.teachingeducation.institutions.domain.Institution;
import com.yowyob.teachingeducation.institutions.domain.TransitionInstitution;
import com.yowyob.teachingeducation.institutions.domain.TypeInstitution;
import com.yowyob.teachingeducation.kernel.KernelAppel;
import com.yowyob.teachingeducation.shared.autorisation.application.port.out.AutorisationRepositoryPort;
import com.yowyob.teachingeducation.shared.autorisation.application.service.AutorisationService;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.autorisation.domain.RolePlateforme;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

class InstitutionServiceTest {

    private FauxDepotInstitution depot;
    private FauxDepotAutorisation depotAutorisations;
    private AutorisationService autorisations;
    private FauxOrganisationKernelPort kernelOrg;
    private FauxKycKernelPort kernelKyc;
    private InscriptionInstitutionService inscriptionService;
    private VerificationInstitutionService verificationService;

    @BeforeEach
    void preparer() {
        depot = new FauxDepotInstitution();
        depotAutorisations = new FauxDepotAutorisation();
        autorisations = new AutorisationService(depotAutorisations);
        kernelOrg = new FauxOrganisationKernelPort();
        kernelKyc = new FauxKycKernelPort();
        ContexteRequete contexte = new ContexteRequete(autorisations);
        inscriptionService = new InscriptionInstitutionService(contexte, depot, autorisations, kernelOrg, kernelKyc);
        verificationService = new VerificationInstitutionService(contexte, depot, autorisations, kernelOrg);

        autorisations.attribuerPlateforme("plat-1", RolePlateforme.ADMINISTRATEUR).block();
        autorisations.attribuerPlateforme("plat-2", RolePlateforme.ADMINISTRATEUR).block();
    }

    @Test
    void inscriptionNominaleAttribueRoleAdminEtSynchroniseKernel() {
        InscrireInstitutionCommande cmd = new InscrireInstitutionCommande(
                "Institut Supérieur du Littoral", "Cameroun", "isl-dla", TypeInstitution.ECOLE,
                "Pr Aminatou", "contact@isl.cm", "cni-1", List.of("arrete.pdf"), true);

        StepVerifier.create(avecUtilisateur("admin-isl", inscriptionService.inscrire(cmd)))
                .assertNext(inst -> {
                    assertThat(inst.etat()).isEqualTo(EtatInstitution.EN_ATTENTE);
                    assertThat(inst.dossierComplet()).isTrue();
                    assertThat(inst.kycVerifie()).isTrue();
                    assertThat(inst.organisationKernelId()).isEqualTo("org-kernel-1");
                })
                .verifyComplete();

        UUID id = depot.institutions.keySet().iterator().next();
        assertThat(autorisations.rolesDans("admin-isl", id).block()).containsExactly(RoleCampus.ADMINISTRATEUR);
        assertThat(depot.transitions).hasSize(1);
        assertThat(depot.transitions.getFirst().action()).isEqualTo("INSCRIPTION_SOUMISE");
    }

    @Test
    void emailOuCodeEnDoublonEstRefuseEnConflit() {
        InscrireInstitutionCommande cmd1 = new InscrireInstitutionCommande(
                "ISL", "Cameroun", "ISL-DLA", TypeInstitution.ECOLE,
                "Pr A", "contact@isl.cm", null, List.of("doc.pdf"), true);
        avecUtilisateur("u1", inscriptionService.inscrire(cmd1)).block();

        InscrireInstitutionCommande memeEmail = new InscrireInstitutionCommande(
                "Autre", "Cameroun", "AUTRE", TypeInstitution.ECOLE,
                "Pr B", "CONTACT@ISL.CM", null, List.of("doc.pdf"), true);
        StepVerifier.create(avecUtilisateur("u2", inscriptionService.inscrire(memeEmail)))
                .expectErrorSatisfies(e -> assertThat(((Erreurs.Conflit) e).code())
                        .isEqualTo("EMAIL_INSTITUTIONNEL_DEJA_UTILISE"))
                .verify();

        InscrireInstitutionCommande memeCode = new InscrireInstitutionCommande(
                "Autre", "Cameroun", "isl-dla", TypeInstitution.ECOLE,
                "Pr B", "autre@univ.cm", null, List.of("doc.pdf"), true);
        StepVerifier.create(avecUtilisateur("u2", inscriptionService.inscrire(memeCode)))
                .expectErrorSatisfies(e -> assertThat(((Erreurs.Conflit) e).code())
                        .isEqualTo("CODE_INSTITUTION_DEJA_UTILISE"))
                .verify();
    }

    @Test
    void dossierIncompletNEstPasDansLaFileAvantCompletion() {
        Institution incomplet = avecUtilisateur("u1", inscriptionService.inscrire(new InscrireInstitutionCommande(
                "École Incomplète", "Cameroun", "INC-01", TypeInstitution.ECOLE,
                "M. X", "inc@ecole.cm", null, List.of(), false))).block();

        Institution complet = avecUtilisateur("u2", inscriptionService.inscrire(new InscrireInstitutionCommande(
                "École Complète", "Cameroun", "CMP-01", TypeInstitution.ECOLE,
                "M. Y", "cmp@ecole.cm", "cni-y", List.of("arrete.pdf"), true))).block();

        StepVerifier.create(avecUtilisateur("plat-1", verificationService.fileVerification(PageDemandee.de(0, 20))))
                .assertNext(page -> {
                    assertThat(page.total()).isEqualTo(1);
                    assertThat(page.elements()).extracting(Institution::id).containsExactly(complet.id());
                })
                .verifyComplete();

        // Un tiers ne peut pas compléter le dossier.
        StepVerifier.create(avecUtilisateur("intrus", inscriptionService.completerDossier(
                        new CompleterDossierCommande(incomplet.id(), "cni-x", List.of("statuts.pdf"), true))))
                .expectError(Erreurs.AccesRefuse.class)
                .verify();

        // L'administrateur de l'institution complète et soumet : elle entre dans la file.
        avecUtilisateur("u1", inscriptionService.completerDossier(
                new CompleterDossierCommande(incomplet.id(), "cni-x", List.of("statuts.pdf"), true))).block();

        StepVerifier.create(avecUtilisateur("plat-1", verificationService.fileVerification(PageDemandee.de(0, 20))))
                .assertNext(page -> assertThat(page.total()).isEqualTo(2))
                .verifyComplete();
    }

    @Test
    void fileVerificationRefuseeAuxNonAdministrateursDePlateforme() {
        StepVerifier.create(avecUtilisateur("simple-user", verificationService.fileVerification(PageDemandee.de(0, 20))))
                .expectError(Erreurs.AccesRefuse.class)
                .verify();
    }

    @Test
    void cycleCompletVerificationSuspensionRetablissementRevocation() {
        Institution creee = avecUtilisateur("admin-ecole", inscriptionService.inscrire(new InscrireInstitutionCommande(
                "Université Test", "Cameroun", "UT-01", TypeInstitution.UNIVERSITE,
                "Recteur", "recteur@ut.cm", "cni-r", List.of("decret.pdf"), true))).block();
        UUID id = creee.id();

        // Accepter (CU04)
        Institution verifiee = avecUtilisateur("plat-1",
                verificationService.verifier(id, DecisionVerification.ACCEPTER, null)).block();
        assertThat(verifiee.etat()).isEqualTo(EtatInstitution.VERIFIEE);
        assertThat(kernelOrg.actions).containsExactly("create:UT-01", "approve:org-kernel-1");

        // Suspendre (CU05)
        Institution suspendue = avecUtilisateur("plat-1",
                verificationService.suspendre(id, "Maintenance sécurité")).block();
        assertThat(suspendue.etat()).isEqualTo(EtatInstitution.SUSPENDUE);

        // Rétablir (CU05)
        Institution retablie = avecUtilisateur("plat-2", verificationService.retablir(id)).block();
        assertThat(retablie.etat()).isEqualTo(EtatInstitution.VERIFIEE);

        // Demander révocation par plat-1 puis confirmer par plat-2 (CU05)
        avecUtilisateur("plat-1", verificationService.demanderRevocation(id, "Fermeture légale")).block();
        StepVerifier.create(avecUtilisateur("plat-1", verificationService.confirmerRevocation(id, true)))
                .expectErrorSatisfies(e -> assertThat(((Erreurs.RegleMetier) e).code())
                        .isEqualTo("SECOND_ADMINISTRATEUR_REQUIS"))
                .verify();

        Institution revoquee = avecUtilisateur("plat-2", verificationService.confirmerRevocation(id, true)).block();
        assertThat(revoquee.etat()).isEqualTo(EtatInstitution.REVOQUEE);
        assertThat(kernelOrg.actions).contains(
                "suspend:org-kernel-1",
                "reopen:org-kernel-1",
                "close:org-kernel-1");

        // Historique accessible à l'admin de l'institution, refusé à un tiers.
        StepVerifier.create(avecUtilisateur("intrus", verificationService.historique(id)))
                .expectError(Erreurs.AccesRefuse.class)
                .verify();

        List<TransitionInstitution> journal = avecUtilisateur("admin-ecole", verificationService.historique(id))
                .collectList().block();
        assertThat(journal).extracting(TransitionInstitution::action).containsExactly(
                "INSCRIPTION_SOUMISE",
                "VERIFICATION_ACCEPTEE",
                "SUSPENSION",
                "RETABLISSEMENT",
                "DEMANDE_REVOCATION",
                "REVOCATION_CONFIRMEE");
    }

    @Test
    void verificationIntrouvableRenvoie404() {
        StepVerifier.create(avecUtilisateur("plat-1",
                        verificationService.verifier(UUID.randomUUID(), DecisionVerification.ACCEPTER, null)))
                .expectError(Erreurs.RessourceIntrouvable.class)
                .verify();
    }

    private static <T> Mono<T> avecUtilisateur(String id, Mono<T> mono) {
        Jwt jwt = Jwt.withTokenValue("jeton-" + id)
                .header("alg", "none")
                .subject(id)
                .claim("email", id + "@test.cm")
                .claim("preferredUsername", id)
                .build();
        return mono.contextWrite(ReactiveSecurityContextHolder.withAuthentication(
                new JwtAuthenticationToken(jwt, List.of())));
    }

    private static <T> Flux<T> avecUtilisateur(String id, Flux<T> flux) {
        Jwt jwt = Jwt.withTokenValue("jeton-" + id)
                .header("alg", "none")
                .subject(id)
                .claim("email", id + "@test.cm")
                .claim("preferredUsername", id)
                .build();
        return flux.contextWrite(ReactiveSecurityContextHolder.withAuthentication(
                new JwtAuthenticationToken(jwt, List.of())));
    }

    static class FauxDepotInstitution implements InstitutionRepositoryPort {
        final Map<UUID, Institution> institutions = new ConcurrentHashMap<>();
        final List<TransitionInstitution> transitions = new CopyOnWriteArrayList<>();

        @Override
        public Mono<Institution> creer(Institution institution) {
            institutions.put(institution.id(), institution);
            return Mono.just(institution);
        }

        @Override
        public Mono<Institution> mettreAJour(Institution institution) {
            institutions.put(institution.id(), institution);
            return Mono.just(institution);
        }

        @Override
        public Mono<Institution> trouver(UUID institutionId) {
            return Mono.justOrEmpty(institutions.get(institutionId));
        }

        @Override
        public Mono<Boolean> existeParEmail(String emailInstitutionnel) {
            return Mono.just(institutions.values().stream()
                    .anyMatch(i -> i.emailInstitutionnel().equalsIgnoreCase(emailInstitutionnel)));
        }

        @Override
        public Mono<Boolean> existeParCode(String code) {
            return Mono.just(institutions.values().stream()
                    .anyMatch(i -> i.code().equalsIgnoreCase(code)));
        }

        @Override
        public Flux<Institution> fileEnAttente(PageDemandee page) {
            List<Institution> filtrees = institutions.values().stream()
                    .filter(i -> i.etat() == EtatInstitution.EN_ATTENTE && i.dossierComplet())
                    .sorted(Comparator.comparing(Institution::soumisLe, Comparator.nullsLast(Instant::compareTo)))
                    .skip(page.decalage())
                    .limit(page.taille())
                    .toList();
            return Flux.fromIterable(filtrees);
        }

        @Override
        public Mono<Long> compterFileEnAttente() {
            return Mono.just(institutions.values().stream()
                    .filter(i -> i.etat() == EtatInstitution.EN_ATTENTE && i.dossierComplet())
                    .count());
        }

        @Override
        public Flux<Institution> pageParEtat(EtatInstitution etat, PageDemandee page) {
            List<Institution> filtrees = institutions.values().stream()
                    .filter(i -> etat == null || i.etat() == etat)
                    .sorted(Comparator.comparing(Institution::creeLe).reversed())
                    .skip(page.decalage())
                    .limit(page.taille())
                    .toList();
            return Flux.fromIterable(filtrees);
        }

        @Override
        public Mono<Long> compterParEtat(EtatInstitution etat) {
            return Mono.just(institutions.values().stream()
                    .filter(i -> etat == null || i.etat() == etat)
                    .count());
        }

        @Override
        public Mono<Void> enregistrerTransition(TransitionInstitution transition) {
            transitions.add(transition);
            return Mono.empty();
        }

        @Override
        public Flux<TransitionInstitution> historique(UUID institutionId) {
            return Flux.fromIterable(transitions.stream()
                    .filter(t -> t.institutionId().equals(institutionId))
                    .toList());
        }
    }

    static class FauxOrganisationKernelPort implements OrganisationKernelPort {
        final List<String> actions = new ArrayList<>();
        private int compteur = 0;

        @Override
        public Mono<String> creerOrganisation(Institution institution, KernelAppel appel) {
            actions.add("create:" + institution.code());
            return Mono.just("org-kernel-" + (++compteur));
        }

        @Override
        public Mono<Void> approuver(String organisationKernelId) {
            actions.add("approve:" + organisationKernelId);
            return Mono.empty();
        }

        @Override
        public Mono<Void> refuser(String organisationKernelId, String motif) {
            actions.add("reject:" + organisationKernelId);
            return Mono.empty();
        }

        @Override
        public Mono<Void> suspendre(String organisationKernelId, String motif) {
            actions.add("suspend:" + organisationKernelId);
            return Mono.empty();
        }

        @Override
        public Mono<Void> retablir(String organisationKernelId) {
            actions.add("reopen:" + organisationKernelId);
            return Mono.empty();
        }

        @Override
        public Mono<Void> fermer(String organisationKernelId, String motif) {
            actions.add("close:" + organisationKernelId);
            return Mono.empty();
        }
    }

    static class FauxKycKernelPort implements KycKernelPort {
        @Override
        public Mono<Boolean> verifierIdentite(String representantLegal, String pieceIdentiteRef, KernelAppel appel) {
            return Mono.just(pieceIdentiteRef != null && !pieceIdentiteRef.isBlank());
        }
    }

    static class FauxDepotAutorisation implements AutorisationRepositoryPort {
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
            return Flux.fromIterable(campus).filter(l -> l.utilisateurId().equals(u))
                    .map(l -> new RoleDansInstitution(l.institutionId(), l.role()));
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
        public Flux<RolePlateforme> rolesPlateforme(String u) {
            return Flux.fromIterable(plateforme).filter(l -> l.utilisateurId().equals(u)).map(LignePlateforme::role);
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
