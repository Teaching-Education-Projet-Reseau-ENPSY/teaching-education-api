package com.yowyob.teachingeducation.institutions.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.yowyob.teachingeducation.institutions.application.port.in.InscrireInstitutionUseCase.CompleterDossierCommande;
import com.yowyob.teachingeducation.institutions.application.port.in.InscrireInstitutionUseCase.InscrireInstitutionCommande;
import com.yowyob.teachingeducation.institutions.application.port.in.ConsultationInstitution;
import com.yowyob.teachingeducation.institutions.application.port.out.InstitutionRepositoryPort;
import com.yowyob.teachingeducation.institutions.application.port.out.PiecesInstitutionPort;
import com.yowyob.teachingeducation.institutions.domain.DecisionVerification;
import com.yowyob.teachingeducation.institutions.domain.EtatInstitution;
import com.yowyob.teachingeducation.institutions.domain.Institution;
import com.yowyob.teachingeducation.institutions.domain.TransitionInstitution;
import com.yowyob.teachingeducation.institutions.domain.TypeInstitution;
import com.yowyob.teachingeducation.shared.evenement.EvenementAPublier;
import com.yowyob.teachingeducation.shared.evenement.PublicationEvenements;
import com.yowyob.teachingeducation.shared.autorisation.application.port.out.AutorisationRepositoryPort;
import com.yowyob.teachingeducation.shared.autorisation.application.service.AutorisationService;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.autorisation.domain.RolePlateforme;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import java.time.Instant;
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
    private FauxPiecesInstitutionPort pieces;
    private FauxPublicationEvenements evenements;
    private InscriptionInstitutionService inscriptionService;
    private VerificationInstitutionService verificationService;

    @BeforeEach
    void preparer() {
        depot = new FauxDepotInstitution();
        depotAutorisations = new FauxDepotAutorisation();
        autorisations = new AutorisationService(depotAutorisations);
        pieces = new FauxPiecesInstitutionPort();
        evenements = new FauxPublicationEvenements();
        ContexteRequete contexte = new ContexteRequete(autorisations);
        inscriptionService = new InscriptionInstitutionService(contexte, depot, autorisations, pieces, evenements);
        verificationService = new VerificationInstitutionService(contexte, depot, autorisations, evenements);

        autorisations.attribuerPlateforme("plat-1", RolePlateforme.ADMINISTRATEUR).block();
        autorisations.attribuerPlateforme("plat-2", RolePlateforme.ADMINISTRATEUR).block();
    }

    @Test
    void inscriptionNominaleAttribueRoleAdminEtPublieLaSoumission() {
        InscrireInstitutionCommande cmd = new InscrireInstitutionCommande(
                "Institut Supérieur du Littoral", "Cameroun", "isl-dla", TypeInstitution.ECOLE,
                "Pr Aminatou", "contact@isl.cm", "cni-1", List.of("arrete.pdf"), true);

        StepVerifier.create(avecUtilisateur("admin-isl", inscriptionService.inscrire(cmd)))
                .assertNext(inst -> {
                    assertThat(inst.etat()).isEqualTo(EtatInstitution.EN_ATTENTE);
                    assertThat(inst.dossierComplet()).isTrue();
                    assertThat(inst.kycVerifie()).isFalse();
                    assertThat(inst.organisationKernelId()).isNull();
                })
                .verifyComplete();

        UUID id = depot.institutions.keySet().iterator().next();
        assertThat(autorisations.rolesDans("admin-isl", id).block()).containsExactly(RoleCampus.ADMINISTRATEUR);
        assertThat(depot.transitions).hasSize(1);
        assertThat(depot.transitions.getFirst().action()).isEqualTo("INSCRIPTION_SOUMISE");
        assertThat(evenements.evenements).extracting(EvenementAPublier::type)
                .containsExactly("institutions.institution.soumise");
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
        assertThat(depot.creerAppels).isEqualTo(1);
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
    void dossierRefusePeutEtreCorrigeEtResoumisDansLaMemeInstitution() {
        Institution creee = avecUtilisateur("admin-isl", inscriptionService.inscrire(new InscrireInstitutionCommande(
                "Institut Littoral", "Cameroun", "ISL-02", TypeInstitution.ECOLE,
                "Pr A", "a@isl.cm", "cni-initiale", List.of("arrete-initial.pdf"), true))).block();

        Institution refusee = avecUtilisateur("plat-1",
                verificationService.verifier(creee.id(), DecisionVerification.REFUSER, "Pièce illisible")).block();
        assertThat(refusee.etat()).isEqualTo(EtatInstitution.REFUSEE);

        Institution resoumise = avecUtilisateur("admin-isl", inscriptionService.completerDossier(
                new CompleterDossierCommande(
                        creee.id(), "cni-corrigee", List.of("arrete-corrige.pdf"), true))).block();

        assertThat(resoumise.id()).isEqualTo(creee.id());
        assertThat(resoumise.etat()).isEqualTo(EtatInstitution.EN_ATTENTE);
        assertThat(resoumise.motifDecision()).isNull();
        assertThat(depot.transitions).extracting(TransitionInstitution::action).containsExactly(
                "INSCRIPTION_SOUMISE", "VERIFICATION_REFUSEE", "DOSSIER_RESOUMIS");
        assertThat(evenements.evenements).extracting(EvenementAPublier::type).containsExactly(
                "institutions.institution.soumise",
                "institutions.institution.refusee",
                "institutions.institution.soumise");
        assertThat(evenements.evenements.get(0).cleIdempotence())
                .isNotEqualTo(evenements.evenements.get(2).cleIdempotence());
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
        assertThat(evenements.evenements).extracting(EvenementAPublier::type).containsExactly(
                "institutions.institution.soumise",
                "institutions.institution.verifiee",
                "institutions.institution.suspendue",
                "institutions.institution.retablie",
                "institutions.institution.revoquee");

        // Historique accessible à l'admin de l'institution, refusé à un tiers.
        StepVerifier.create(avecUtilisateur("intrus", verificationService.historique(id)))
                .expectError(Erreurs.AccesRefuse.class)
                .verify();
        StepVerifier.create(avecUtilisateur("etudiant", verificationService.historique(id)))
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
    void etudiantObtientSeulementLeResumePublicDeLinstitution() {
        Institution institution = avecUtilisateur("admin-ecole", inscriptionService.inscrire(new InscrireInstitutionCommande(
                "Université Test", "Cameroun", "UT-02", TypeInstitution.UNIVERSITE,
                "Recteur", "recteur@ut.cm", null, List.of(), false))).block();
        autorisations.attribuer(institution.id(), "etudiant", RoleCampus.ETUDIANT).block();

        StepVerifier.create(avecUtilisateur("etudiant", inscriptionService.consulter(institution.id())))
                .assertNext(consultation -> {
                    assertThat(consultation).isInstanceOf(ConsultationInstitution.Resume.class);
                    ConsultationInstitution.Resume resume = (ConsultationInstitution.Resume) consultation;
                    assertThat(resume.nom()).isEqualTo("Université Test");
                    assertThat(resume.code()).isEqualTo("UT-02");
                    assertThat(resume.badgeVerifie()).isFalse();
                    assertThat(resume.organisationKernelId()).isNull();
                })
                .verifyComplete();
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
        int creerAppels;

        @Override
        public Flux<Institution> sansOrganisationKernel() {
            return Flux.fromIterable(institutions.values())
                    .filter(i -> i.organisationKernelId() == null || i.organisationKernelId().isBlank());
        }

        @Override
        public Mono<Institution> creer(Institution institution) {
            creerAppels++;
            institutions.put(institution.id(), institution);
            return Mono.just(institution);
        }

        @Override
        public Mono<Institution> mettreAJour(Institution institution) {
            institutions.put(institution.id(), institution);
            return Mono.just(institution);
        }

        @Override
        public Mono<Institution> mettreAJourSiEtat(Institution institution, EtatInstitution etatLu, Instant modifieeLeLue) {
            Institution actuelle = institutions.get(institution.id());
            if (actuelle == null || actuelle.etat() != etatLu || !actuelle.modifieeLe().equals(modifieeLeLue)) {
                return Mono.error(new Erreurs.Conflit("ETAT_MODIFIE", "L'état de l'institution a changé."));
            }
            institutions.put(institution.id(), institution);
            return Mono.just(institution);
        }

        @Override
        public Mono<Void> lierOrganisationKernelSiAbsente(UUID institutionId, String organisationKernelId) {
            return Mono.empty();
        }

        @Override
        public Mono<Void> marquerKycVerifie(UUID institutionId) {
            return Mono.empty();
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
        public Flux<String> utilisateursAyant(UUID i, RoleCampus r) {
            return Flux.fromIterable(campus)
                    .filter(l -> l.institutionId().equals(i) && l.role() == r)
                    .map(Ligne::utilisateurId);
        }

        @Override
        public Flux<RolePlateforme> rolesPlateforme(String u) {
            return Flux.fromIterable(plateforme).filter(l -> l.utilisateurId().equals(u)).map(LignePlateforme::role);
        }

        @Override
        public Flux<String> utilisateursPlateforme(RolePlateforme role) {
            return Flux.fromIterable(plateforme)
                    .filter(l -> l.role() == role)
                    .map(LignePlateforme::utilisateurId);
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

    static class FauxPiecesInstitutionPort implements PiecesInstitutionPort {
        @Override
        public Mono<String> verifierEtRattacher(String reference, UUID institutionId) {
            return Mono.just(reference);
        }
    }

    static class FauxPublicationEvenements implements PublicationEvenements {
        final List<EvenementAPublier> evenements = new CopyOnWriteArrayList<>();

        @Override
        public Mono<Boolean> publier(EvenementAPublier evenement) {
            return Mono.fromSupplier(() -> {
                evenements.add(evenement);
                return true;
            });
        }
    }
}
