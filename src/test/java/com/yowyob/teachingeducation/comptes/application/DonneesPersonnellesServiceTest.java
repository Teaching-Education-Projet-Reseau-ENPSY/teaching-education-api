package com.yowyob.teachingeducation.comptes.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.yowyob.teachingeducation.comptes.application.port.in.GererDonneesPersonnellesUseCase.ConsentementEnregistre;
import com.yowyob.teachingeducation.comptes.application.port.in.GererDonneesPersonnellesUseCase.ConsentirCommande;
import com.yowyob.teachingeducation.comptes.application.port.in.GererDonneesPersonnellesUseCase.MonCompte;
import com.yowyob.teachingeducation.comptes.application.port.out.ConsentementRepositoryPort;
import com.yowyob.teachingeducation.comptes.application.service.DonneesPersonnellesService;
import com.yowyob.teachingeducation.comptes.domain.Consentement;
import com.yowyob.teachingeducation.comptes.domain.DocumentConsentement;
import com.yowyob.teachingeducation.comptes.domain.PolitiqueConfidentialite;
import com.yowyob.teachingeducation.shared.autorisation.application.port.in.GererAutorisationsUseCase;
import com.yowyob.teachingeducation.shared.autorisation.domain.Appartenance;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.autorisation.domain.RolePlateforme;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import com.yowyob.teachingeducation.shared.web.ErreurApplication;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

/** Droits et règles du cas CU02 (consulter, consentir), avec des ports en mémoire. */
class DonneesPersonnellesServiceTest {

    private static final DocumentConsentement POLITIQUE = DocumentConsentement.POLITIQUE_CONFIDENTIALITE;

    private final FauxDepot depot = new FauxDepot();
    private final FaussesAutorisations autorisations = new FaussesAutorisations();

    private DonneesPersonnellesService service(String version) {
        return new DonneesPersonnellesService(new ContexteRequete(autorisations), autorisations, depot,
                new PolitiqueConfidentialite(version, LocalDate.of(2026, 12, 1)));
    }

    private final DonneesPersonnellesService service = service("2026-12");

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
    void sansConsentementLeConsentementEstRequis() {
        MonCompte moi = en("u1", service.consulter()).block();

        assertThat(moi.id()).isEqualTo("u1");
        assertThat(moi.email()).isEqualTo("u1@exemple.cm");
        assertThat(moi.consentementRequis()).isTrue();
        assertThat(moi.dernierConsentement()).isNull();
        assertThat(moi.politiqueEnVigueur().version()).isEqualTo("2026-12");
    }

    @Test
    void consentirCreePuisRendLExistantSansDoublon() {
        ConsentementEnregistre premier = en("u1", service.consentir(new ConsentirCommande(POLITIQUE, "2026-12"))).block();
        ConsentementEnregistre second = en("u1", service.consentir(new ConsentirCommande(POLITIQUE, "2026-12"))).block();

        assertThat(premier.cree()).isTrue();
        assertThat(second.cree()).isFalse();
        assertThat(second.consentement().id()).isEqualTo(premier.consentement().id());
        assertThat(depot.lignes).hasSize(1);
        assertThat(en("u1", service.consulter()).block().consentementRequis()).isFalse();
    }

    @Test
    void uneVersionPerimeeEstRefusee() {
        codeAttendu(en("u1", service.consentir(new ConsentirCommande(POLITIQUE, "2026-06"))), 409, "POLITIQUE_PERIMEE");
        assertThat(depot.lignes).isEmpty();
    }

    @Test
    void uneNouvellePolitiqueRedemandeLeConsentement() {
        en("u1", service("2026-06").consentir(new ConsentirCommande(POLITIQUE, "2026-06"))).block();

        MonCompte moi = en("u1", service.consulter()).block();

        assertThat(moi.consentementRequis()).isTrue();
        assertThat(moi.dernierConsentement().version()).isEqualTo("2026-06");
    }

    @Test
    void leConsentementDUnUtilisateurNeVautPasPourUnAutre() {
        en("u1", service.consentir(new ConsentirCommande(POLITIQUE, "2026-12"))).block();

        assertThat(en("u2", service.consulter()).block().consentementRequis()).isTrue();
        assertThat(en("u2", service.consentements(PageDemandee.de(0, 20))).block().total()).isZero();
    }

    @Test
    void uneRequeteSimultaneeArriveePremiereDonneLeConsentementExistant() {
        Consentement gagnant = Consentement.nouveau("u1", POLITIQUE, "2026-12");
        depot.concurrent = gagnant;

        ConsentementEnregistre r = en("u1", service.consentir(new ConsentirCommande(POLITIQUE, "2026-12"))).block();

        assertThat(r.cree()).isFalse();
        assertThat(r.consentement().id()).isEqualTo(gagnant.id());
        assertThat(depot.lignes).hasSize(1);
    }

    @Test
    void unCompteCampusEstRefuse() {
        autorisations.membres.add("etudiant");

        codeAttendu(en("etudiant", service.consulter()), 403, "COMPTE_CAMPUS");
        codeAttendu(en("etudiant", service.consentir(new ConsentirCommande(POLITIQUE, "2026-12"))), 403, "COMPTE_CAMPUS");
        codeAttendu(en("etudiant", service.consentements(PageDemandee.de(0, 20))), 403, "COMPTE_CAMPUS");
        assertThat(depot.lignes).isEmpty();
    }

    @Test
    void sansJetonNonAuthentifie() {
        codeAttendu(service.consulter(), 401, "NON_AUTHENTIFIE");
    }

    @Test
    void lHistoriqueEstPagineDuPlusRecentAuPlusAncien() {
        depot.lignes.add(new Consentement(UUID.randomUUID(), "u1", POLITIQUE, "2026-01", Instant.parse("2026-01-05T00:00:00Z")));
        depot.lignes.add(new Consentement(UUID.randomUUID(), "u1", POLITIQUE, "2026-06", Instant.parse("2026-06-05T00:00:00Z")));

        var page = en("u1", service.consentements(PageDemandee.de(0, 1))).block();

        assertThat(page.total()).isEqualTo(2);
        assertThat(page.elements()).extracting(Consentement::version).containsExactly("2026-06");
    }

    /** Dépôt en mémoire, avec la même règle d'unicité que la base. */
    static class FauxDepot implements ConsentementRepositoryPort {
        final List<Consentement> lignes = new CopyOnWriteArrayList<>();
        /** Consentement inséré par une autre requête juste avant notre insertion. */
        Consentement concurrent;

        private Flux<Consentement> de(String utilisateurId) {
            return Flux.fromIterable(lignes).filter(c -> c.utilisateurId().equals(utilisateurId))
                    .sort(Comparator.comparing(Consentement::accepteLe).reversed());
        }

        @Override
        public Mono<Consentement> trouver(String utilisateurId, DocumentConsentement document, String version) {
            return de(utilisateurId).filter(c -> c.document() == document && c.version().equals(version)).next();
        }

        @Override
        public Mono<Consentement> dernier(String utilisateurId, DocumentConsentement document) {
            return de(utilisateurId).filter(c -> c.document() == document).next();
        }

        @Override
        public Mono<Boolean> inserer(Consentement c) {
            return Mono.fromSupplier(() -> {
                if (concurrent != null) {
                    lignes.add(concurrent);
                    concurrent = null;
                }
                boolean doublon = lignes.stream().anyMatch(l -> l.utilisateurId().equals(c.utilisateurId())
                        && l.document() == c.document() && l.version().equals(c.version()));
                if (!doublon) {
                    lignes.add(c);
                }
                return !doublon;
            });
        }

        @Override
        public Flux<Consentement> page(String utilisateurId, PageDemandee page) {
            return de(utilisateurId).skip(page.decalage()).take(page.taille());
        }

        @Override
        public Mono<Long> compter(String utilisateurId) {
            return de(utilisateurId).count();
        }
    }

    /** Seules les appartenances servent ici : membre d'une institution = compte campus. */
    static class FaussesAutorisations implements GererAutorisationsUseCase {
        final Set<String> membres = new java.util.HashSet<>();

        @Override
        public Flux<Appartenance> appartenancesDe(String utilisateurId) {
            return membres.contains(utilisateurId)
                    ? Flux.just(new Appartenance(UUID.randomUUID(), utilisateurId, Set.of(RoleCampus.ETUDIANT)))
                    : Flux.empty();
        }

        @Override
        public Mono<Set<RoleCampus>> rolesDans(String utilisateurId, UUID institutionId) {
            return Mono.just(Set.of());
        }

        @Override
        public Flux<String> utilisateursAyant(UUID institutionId, RoleCampus role) {
            return Flux.empty();
        }

        @Override
        public Mono<Void> attribuer(UUID institutionId, String utilisateurId, RoleCampus role) {
            return Mono.error(new UnsupportedOperationException());
        }

        @Override
        public Mono<Void> retirer(UUID institutionId, String utilisateurId, RoleCampus role) {
            return Mono.error(new UnsupportedOperationException());
        }

        @Override
        public Mono<Void> retirerDeInstitution(UUID institutionId, String utilisateurId) {
            return Mono.error(new UnsupportedOperationException());
        }

        @Override
        public Mono<Set<RolePlateforme>> rolesPlateformeDe(String utilisateurId) {
            return Mono.just(Set.of());
        }

        @Override
        public Flux<String> utilisateursPlateforme(RolePlateforme role) {
            return Flux.empty();
        }

        @Override
        public Mono<Void> attribuerPlateforme(String utilisateurId, RolePlateforme role) {
            return Mono.error(new UnsupportedOperationException());
        }

        @Override
        public Mono<Void> retirerPlateforme(String utilisateurId, RolePlateforme role) {
            return Mono.error(new UnsupportedOperationException());
        }
    }
}
