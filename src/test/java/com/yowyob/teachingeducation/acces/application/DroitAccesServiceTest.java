package com.yowyob.teachingeducation.acces.application;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.yowyob.teachingeducation.acces.application.port.in.AccorderDroitUseCase.AccorderDroitCommande;
import com.yowyob.teachingeducation.acces.application.port.in.RevoquerDroitUseCase;
import com.yowyob.teachingeducation.acces.application.port.out.DroitAccesRepositoryPort;
import com.yowyob.teachingeducation.acces.application.service.DroitAccesService;
import com.yowyob.teachingeducation.acces.domain.DroitAcces;
import com.yowyob.teachingeducation.acces.domain.EtatDroit;
import com.yowyob.teachingeducation.acces.domain.OrigineDroit;
import com.yowyob.teachingeducation.acces.domain.TypeCible;
import com.yowyob.teachingeducation.shared.evenement.EvenementAPublier;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

class DroitAccesServiceTest {

    private static final Instant MAINTENANT = Instant.parse("2027-02-01T10:00:00Z");
    private static final UUID INST_A = UUID.fromString("00000000-0000-0000-0000-00000000000a");

    private final List<EvenementAPublier> publies = new ArrayList<>();
    private MemoireDroits memoire;
    private DroitAccesService service;

    @BeforeEach
    void preparer() {
        memoire = new MemoireDroits();
        service = new DroitAccesService(
                memoire,
                evenement -> {
                    publies.add(evenement);
                    return Mono.just(true);
                },
                Clock.fixed(MAINTENANT, ZoneOffset.UTC));
    }

    private AccorderDroitCommande achat(String paiement) {
        return new AccorderDroitCommande("alice", TypeCible.UNITE, "u1", null, OrigineDroit.ACHAT, paiement, null, null);
    }

    private AccorderDroitCommande inscription(String cours) {
        return new AccorderDroitCommande("etudA", TypeCible.COURS, cours, INST_A,
                OrigineDroit.INSCRIPTION, "ins1", null, null);
    }

    @Test
    void uneConfirmationRejoueeNeCreeJamaisUnSecondDroit() {
        DroitAcces premier = service.accorder(achat("pay1")).block();
        for (int i = 0; i < 4; i++) {
            assertEquals(premier.id(), service.accorder(achat("pay1")).block().id());
        }
        assertEquals(1, memoire.table.size());
    }

    @Test
    void leDroitCommenceMaintenantSiAucuneDateDeDebutNEstDonnee() {
        assertEquals(MAINTENANT, service.accorder(achat("pay1")).block().debut());
    }

    @Test
    void laSuspensionPuisLaReactivationRendentLAcces() {
        UUID id = service.accorder(inscription("c1")).block().id();

        assertEquals(1L, service.suspendreParReference(OrigineDroit.INSCRIPTION, "ins1").block());
        assertEquals(0L, service.suspendreParReference(OrigineDroit.INSCRIPTION, "ins1").block());
        assertEquals(EtatDroit.SUSPENDU, memoire.table.get(id).etat());

        assertEquals(1L, service.reactiverParReference(OrigineDroit.INSCRIPTION, "ins1").block());
        assertEquals(EtatDroit.ACTIF, memoire.table.get(id).etat());
    }

    @Test
    void laRevocationToucheAussiLesDroitsSuspendusEtPublieUnEvenement() {
        service.accorder(inscription("c1")).block();
        service.accorder(inscription("c2")).block();
        service.suspendreParReference(OrigineDroit.INSCRIPTION, "ins1").block();

        assertEquals(2L, service.revoquerParReference(OrigineDroit.INSCRIPTION, "ins1", "désinscription").block());
        assertEquals(2, publies.size());
        assertEquals("acces.droit.revoque", publies.get(0).type());
        assertEquals(0L, service.revoquerParReference(OrigineDroit.INSCRIPTION, "ins1", "désinscription").block());
        assertEquals(0L, service.reactiverParReference(OrigineDroit.INSCRIPTION, "ins1").block());
    }

    @Test
    void unRemboursementPartielNeRevoqueQueLesCiblesRembourseesDuPaiement() {
        UUID u1 = service.accorder(new AccorderDroitCommande("alice", TypeCible.UNITE, "u1", null,
                OrigineDroit.ACHAT, "pay1", null, null)).block().id();
        UUID u2 = service.accorder(new AccorderDroitCommande("alice", TypeCible.UNITE, "u2", null,
                OrigineDroit.ACHAT, "pay1", null, null)).block().id();
        UUID autre = service.accorder(new AccorderDroitCommande("alice", TypeCible.UNITE, "u1", null,
                OrigineDroit.ACHAT, "pay2", null, null)).block().id();

        assertEquals(1L, service.revoquerParReferenceEtCibles(OrigineDroit.ACHAT, "pay1",
                List.of(new RevoquerDroitUseCase.Cible(TypeCible.UNITE, "u1")), "remboursement").block());

        assertEquals(EtatDroit.REVOQUE, memoire.table.get(u1).etat());
        assertEquals(EtatDroit.ACTIF, memoire.table.get(u2).etat());
        assertEquals(EtatDroit.ACTIF, memoire.table.get(autre).etat());
        assertEquals(0L, service.revoquerParReferenceEtCibles(OrigineDroit.ACHAT, "pay1",
                List.of(new RevoquerDroitUseCase.Cible(TypeCible.UNITE, "u1")), "remboursement").block());
    }

    /** Dépôt en mémoire respectant le contrat du port. */
    private static final class MemoireDroits implements DroitAccesRepositoryPort {
        private final Map<UUID, DroitAcces> table = new ConcurrentHashMap<>();

        @Override
        public Mono<DroitAcces> enregistrer(DroitAcces droit) {
            return trouverIdempotent(droit.utilisateurId(), droit.cibleType(), droit.cibleId(), droit.origine(),
                    droit.referenceOrigine())
                    .switchIfEmpty(Mono.fromSupplier(() -> {
                        table.put(droit.id(), droit);
                        return droit;
                    }));
        }

        @Override
        public Mono<DroitAcces> trouverIdempotent(String utilisateurId, TypeCible type, String cibleId,
                OrigineDroit origine, String reference) {
            return Flux.fromIterable(table.values())
                    .filter(d -> d.utilisateurId().equals(utilisateurId) && d.cibleType() == type
                            && d.cibleId().equals(cibleId) && d.origine() == origine
                            && d.referenceOrigine().equals(reference))
                    .next();
        }

        @Override
        public Flux<DroitAcces> droitsActifsPourUnite(String utilisateurId, String uniteId, String coursId) {
            return nonRevoquesDe(utilisateurId)
                    .filter(d -> d.etat() == EtatDroit.ACTIF)
                    .filter(d -> d.cibleId().equals(uniteId) || d.cibleId().equals(coursId));
        }

        @Override
        public Flux<DroitAcces> nonRevoquesParReference(OrigineDroit origine, String reference) {
            return Flux.fromIterable(table.values())
                    .filter(d -> d.origine() == origine && d.referenceOrigine().equals(reference)
                            && d.etat() != EtatDroit.REVOQUE);
        }

        @Override
        public Flux<DroitAcces> nonRevoquesDe(String utilisateurId) {
            return Flux.fromIterable(table.values())
                    .filter(d -> d.utilisateurId().equals(utilisateurId) && d.etat() != EtatDroit.REVOQUE);
        }

        @Override
        public Mono<DroitAcces> mettreAJour(DroitAcces droit) {
            return Mono.fromSupplier(() -> {
                table.put(droit.id(), droit);
                return droit;
            });
        }
    }
}
