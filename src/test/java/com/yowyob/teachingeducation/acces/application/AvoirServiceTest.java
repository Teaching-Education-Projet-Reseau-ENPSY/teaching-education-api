package com.yowyob.teachingeducation.acces.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.yowyob.teachingeducation.acces.application.port.out.RegistreRepositoryPort;
import com.yowyob.teachingeducation.acces.application.service.AvoirService;
import com.yowyob.teachingeducation.acces.domain.AvoirInsuffisantException;
import com.yowyob.teachingeducation.acces.domain.Comptes;
import com.yowyob.teachingeducation.acces.domain.Ecriture;
import com.yowyob.teachingeducation.acces.domain.EvenementComptable;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

class AvoirServiceTest {

    /** Registre en mémoire : même contrat que la version PostgreSQL. */
    static class RegistreMemoire implements RegistreRepositoryPort {
        final List<Ecriture> lignes = new ArrayList<>();

        @Override
        public Mono<Boolean> ajouter(EvenementComptable e) {
            if (lignes.stream().anyMatch(l -> l.evenementCle().equals(e.cle()))) {
                return Mono.just(false);
            }
            lignes.addAll(e.ecritures());
            return Mono.just(true);
        }

        @Override
        public Mono<Boolean> existe(String cle) {
            return Mono.just(lignes.stream().anyMatch(l -> l.evenementCle().equals(cle)));
        }

        @Override
        public Mono<Long> solde(String compte) {
            return Mono.just(lignes.stream().filter(l -> l.compte().equals(compte))
                    .mapToLong(Ecriture::montantSigne).sum());
        }

        @Override
        public Mono<Long> soldeEntre(String compte, Instant du, Instant au) {
            return Mono.just(lignes.stream().filter(l -> l.compte().equals(compte)
                            && (du == null || !l.creeLe().isBefore(du)) && (au == null || l.creeLe().isBefore(au)))
                    .mapToLong(Ecriture::montantSigne).sum());
        }

        @Override
        public Mono<EvenementComptable> lire(String cle) {
            List<Ecriture> e = lignes.stream().filter(l -> l.evenementCle().equals(cle)).toList();
            return e.isEmpty() ? Mono.empty() : Mono.just(new EvenementComptable(cle, e));
        }

        @Override
        public Mono<Void> verrouiller(String compte) {
            return Mono.empty();
        }

        @Override
        public Flux<String> evenementsDesequilibres() {
            return Flux.empty();
        }
    }

    private final RegistreMemoire registre = new RegistreMemoire();
    private final AvoirService service = new AvoirService(registre,
            Clock.fixed(Instant.parse("2027-02-01T10:00:00Z"), ZoneOffset.UTC));

    @Test
    void unAvoirCreditEstDisponible() {
        service.crediter("alice", "p1", 5000).block();
        assertEquals(5000L, service.solde("alice").block());
        assertEquals(0L, service.solde("bob").block());
    }

    @Test
    void unEvenementRejoueNeCreditePasDeuxFois() {
        service.crediter("alice", "p1", 5000).block();
        service.crediter("alice", "p1", 5000).block();
        assertEquals(5000L, service.solde("alice").block());
    }

    @Test
    void utiliserUnAvoirLeDiminue() {
        service.crediter("alice", "p1", 5000).block();
        service.debiter("alice", "p2", 3000).block();
        assertEquals(2000L, service.solde("alice").block());
    }

    @Test
    void unDebitRejoueNeDebitePasDeuxFois() {
        service.crediter("alice", "p1", 5000).block();
        service.debiter("alice", "p2", 3000).block();
        service.debiter("alice", "p2", 3000).block();
        assertEquals(2000L, service.solde("alice").block());
    }

    @Test
    void ontNePeutPasUtiliserPlusQueLAvoir() {
        service.crediter("alice", "p1", 1000).block();
        assertThrows(AvoirInsuffisantException.class, () -> service.debiter("alice", "p2", 1001).block());
        assertEquals(1000L, service.solde("alice").block());
    }

    @Test
    void unMontantNulOuNegatifEstRefuse() {
        assertThrows(IllegalArgumentException.class, () -> service.crediter("alice", "p1", 0).block());
        assertThrows(IllegalArgumentException.class, () -> service.debiter("alice", "p2", -1).block());
        assertTrue(registre.lignes.isEmpty());
    }

    @Test
    void chaqueOperationLaisseLeRegistreEquilibre() {
        service.crediter("alice", "p1", 5000).block();
        service.debiter("alice", "p2", 3000).block();
        long total = registre.lignes.stream().mapToLong(Ecriture::montantSigne).sum();
        assertEquals(0L, total);
        assertEquals(2000L, registre.solde(Comptes.avoir("alice")).block());
    }

    @Test
    void unAvoirUtiliseEstRestitueApresRemboursementUneSeuleFois() {
        service.crediter("alice", "p1", 5000).block();
        service.debiter("alice", "p2", 3000).block();
        service.restituer("alice", "p2", 3000).block();
        service.restituer("alice", "p2", 3000).block();
        assertEquals(5000L, service.solde("alice").block());
    }

    @Test
    void onNeRestitueQueCeQuiAEteUtilise() {
        service.crediter("alice", "p1", 5000).block();
        service.restituer("alice", "p9", 3000).block();
        assertEquals(5000L, service.solde("alice").block());
    }
}
