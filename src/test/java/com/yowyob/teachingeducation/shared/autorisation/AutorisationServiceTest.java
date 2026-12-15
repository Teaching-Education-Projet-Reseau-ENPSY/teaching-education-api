package com.yowyob.teachingeducation.shared.autorisation;

import static org.assertj.core.api.Assertions.assertThat;

import com.yowyob.teachingeducation.shared.autorisation.application.port.out.AutorisationRepositoryPort;
import com.yowyob.teachingeducation.shared.autorisation.application.service.AutorisationService;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.autorisation.domain.RolePlateforme;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

class AutorisationServiceTest {

    private final FauxDepot depot = new FauxDepot();
    private final AutorisationService service = new AutorisationService(depot);
    private final UUID institution = UUID.randomUUID();

    @Test
    void attribuerDeuxFoisLeMemeRoleNeCreeQuUneLigne() {
        service.attribuer(institution, "u1", RoleCampus.FORMATEUR).block();
        service.attribuer(institution, "u1", RoleCampus.FORMATEUR).block();

        assertThat(depot.campus).hasSize(1);
        assertThat(service.rolesDans("u1", institution).block()).containsExactly(RoleCampus.FORMATEUR);
    }

    @Test
    void leDernierAdministrateurNePeutPasEtreRetire() {
        service.attribuer(institution, "admin", RoleCampus.ADMINISTRATEUR).block();

        StepVerifier.create(service.retirer(institution, "admin", RoleCampus.ADMINISTRATEUR))
                .expectErrorSatisfies(e -> assertThat(((Erreurs.RegleMetier) e).code()).isEqualTo("DERNIER_ADMINISTRATEUR"))
                .verify();
        assertThat(service.rolesDans("admin", institution).block()).contains(RoleCampus.ADMINISTRATEUR);
    }

    @Test
    void unAdministrateurPeutEtreRetireSIlEnResteUnAutre() {
        service.attribuer(institution, "a1", RoleCampus.ADMINISTRATEUR).block();
        service.attribuer(institution, "a2", RoleCampus.ADMINISTRATEUR).block();

        service.retirer(institution, "a1", RoleCampus.ADMINISTRATEUR).block();

        assertThat(service.rolesDans("a1", institution).block()).isEmpty();
    }

    @Test
    void lesRolesSontPropresAChaqueInstitution() {
        UUID autre = UUID.randomUUID();
        service.attribuer(institution, "u1", RoleCampus.ETUDIANT).block();
        service.attribuer(autre, "u1", RoleCampus.FORMATEUR).block();

        assertThat(service.rolesDans("u1", institution).block()).containsExactly(RoleCampus.ETUDIANT);
        assertThat(service.appartenancesDe("u1").collectList().block()).hasSize(2);
    }

    @Test
    void lesRolesPlateformeSontIndependantsDesInstitutions() {
        service.attribuerPlateforme("p1", RolePlateforme.ADMINISTRATEUR).block();

        assertThat(service.rolesPlateformeDe("p1").block()).containsExactly(RolePlateforme.ADMINISTRATEUR);
        assertThat(service.appartenancesDe("p1").collectList().block()).isEmpty();
    }

    /** Dépôt en mémoire : teste la règle sans base de données. */
    static class FauxDepot implements AutorisationRepositoryPort {
        record Ligne(UUID institutionId, String utilisateurId, RoleCampus role) {
        }

        record LignePlateforme(String utilisateurId, RolePlateforme role) {
        }

        final Set<Ligne> campus = ConcurrentHashMap.newKeySet();
        final Set<LignePlateforme> plateforme = ConcurrentHashMap.newKeySet();

        public Flux<RoleCampus> rolesCampus(String u, UUID i) {
            return Flux.fromIterable(campus).filter(l -> l.utilisateurId().equals(u) && l.institutionId().equals(i)).map(Ligne::role);
        }

        public Flux<RoleDansInstitution> rolesCampusDe(String u) {
            return Flux.fromIterable(campus).filter(l -> l.utilisateurId().equals(u))
                    .map(l -> new RoleDansInstitution(l.institutionId(), l.role()));
        }

        public Mono<Boolean> existe(UUID i, String u, RoleCampus r) {
            return Mono.just(campus.contains(new Ligne(i, u, r)));
        }

        public Mono<Void> ajouter(UUID i, String u, RoleCampus r) {
            return Mono.fromRunnable(() -> campus.add(new Ligne(i, u, r)));
        }

        public Mono<Void> supprimer(UUID i, String u, RoleCampus r) {
            return Mono.fromRunnable(() -> campus.remove(new Ligne(i, u, r)));
        }

        public Mono<Long> compter(UUID i, RoleCampus r) {
            return Flux.fromIterable(campus).filter(l -> l.institutionId().equals(i) && l.role() == r).count();
        }

        public Flux<String> utilisateursAyant(UUID i, RoleCampus r) {
            return Flux.fromIterable(campus).filter(l -> l.institutionId().equals(i) && l.role() == r)
                    .map(Ligne::utilisateurId);
        }

        public Flux<RolePlateforme> rolesPlateforme(String u) {
            return Flux.fromIterable(plateforme).filter(l -> l.utilisateurId().equals(u)).map(LignePlateforme::role);
        }

        @Override
        public Flux<String> utilisateursPlateforme(RolePlateforme role) {
            return Flux.fromIterable(plateforme).filter(l -> l.role() == role).map(LignePlateforme::utilisateurId);
        }

        public Mono<Boolean> existePlateforme(String u, RolePlateforme r) {
            return Mono.just(plateforme.contains(new LignePlateforme(u, r)));
        }

        public Mono<Void> ajouterPlateforme(String u, RolePlateforme r) {
            return Mono.fromRunnable(() -> plateforme.add(new LignePlateforme(u, r)));
        }

        public Mono<Void> supprimerPlateforme(String u, RolePlateforme r) {
            return Mono.fromRunnable(() -> plateforme.remove(new LignePlateforme(u, r)));
        }
    }
}
