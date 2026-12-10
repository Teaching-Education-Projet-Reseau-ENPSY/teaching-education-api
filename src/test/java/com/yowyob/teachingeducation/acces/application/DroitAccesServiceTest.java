package com.yowyob.teachingeducation.acces.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.yowyob.teachingeducation.acces.application.port.in.AccorderDroitUseCase.AccorderDroitCommande;
import com.yowyob.teachingeducation.acces.application.port.out.DroitAccesRepositoryPort;
import com.yowyob.teachingeducation.acces.application.service.DroitAccesService;
import com.yowyob.teachingeducation.acces.domain.ContexteUtilisateur;
import com.yowyob.teachingeducation.acces.domain.DecisionLecture;
import com.yowyob.teachingeducation.acces.domain.DroitAcces;
import com.yowyob.teachingeducation.acces.domain.EtatDroit;
import com.yowyob.teachingeducation.acces.domain.MotifRefus;
import com.yowyob.teachingeducation.acces.domain.OrigineDroit;
import com.yowyob.teachingeducation.acces.domain.PhaseCampus;
import com.yowyob.teachingeducation.acces.domain.TypeCible;
import com.yowyob.teachingeducation.acces.domain.UniteInconnueException;
import com.yowyob.teachingeducation.acces.domain.UniteRef;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

class DroitAccesServiceTest {

    private static final Instant MAINTENANT = Instant.parse("2027-02-01T10:00:00Z");

    private final Map<String, UniteRef> catalogue = Map.of(
            "u1", new UniteRef("u1", "c1", null),
            "u2", new UniteRef("u2", "c2", "instA"));
    private final Map<String, PhaseCampus> phases = new ConcurrentHashMap<>(Map.of("instA", PhaseCampus.ACTIF));
    private MemoireDroits memoire;
    private DroitAccesService service;

    @BeforeEach
    void preparer() {
        memoire = new MemoireDroits();
        service = new DroitAccesService(
                memoire,
                id -> Mono.justOrEmpty(catalogue.get(id)),
                institution -> Mono.justOrEmpty(phases.get(institution)),
                utilisateur -> Mono.just(true),
                Clock.fixed(MAINTENANT, ZoneOffset.UTC));
    }

    private AccorderDroitCommande achat(String paiement) {
        return new AccorderDroitCommande("alice", TypeCible.UNITE, "u1", null, OrigineDroit.ACHAT, paiement, null, null);
    }

    private AccorderDroitCommande inscription(String etudiant, String reference) {
        return new AccorderDroitCommande(etudiant, TypeCible.COURS, "c2", "instA", OrigineDroit.INSCRIPTION, reference, null, null);
    }

    @Test
    void uneConfirmationRejoueeNeCreeJamaisUnSecondDroit() {
        DroitAcces premier = service.accorder(achat("pay1")).block();
        for (int i = 0; i < 4; i++) {
            DroitAcces rejoue = service.accorder(achat("pay1")).block();
            assertEquals(premier.id(), rejoue.id());
        }
        assertEquals(1, memoire.taille());
    }

    @Test
    void leDroitCommenceMaintenantSiAucuneDateDeDebutNEstDonnee() {
        assertEquals(MAINTENANT, service.accorder(achat("pay1")).block().debut());
    }

    @Test
    void unAchatOuvreLaLectureEtUneRevocationLaFerme() {
        service.accorder(achat("pay1")).block();
        ContexteUtilisateur alice = new ContexteUtilisateur("alice", null);
        assertTrue(service.verifier(alice, "u1").block().autorisee());

        service.revoquerTousLesDroits("alice", "suppression du compte").block();
        assertEquals(MotifRefus.AUCUN_DROIT_ACTIF, service.verifier(alice, "u1").block().motif());
    }

    @Test
    void laDesinscriptionRevoqueTousLesDroitsDeLInscription() {
        service.accorder(inscription("etudA", "ins1")).block();
        service.accorder(new AccorderDroitCommande("etudA", TypeCible.COURS, "c3", "instA",
                OrigineDroit.INSCRIPTION, "ins1", null, null)).block();
        ContexteUtilisateur etudiant = new ContexteUtilisateur("etudA", "instA");
        assertTrue(service.verifier(etudiant, "u2").block().autorisee());

        long revoques = service.revoquerParReference(OrigineDroit.INSCRIPTION, "ins1", "désinscription").block();

        assertEquals(2, revoques);
        assertFalse(service.verifier(etudiant, "u2").block().autorisee());
    }

    @Test
    void revoquerDeuxFoisLaMemeReferenceNeRevoqueRienDeNouveau() {
        service.accorder(inscription("etudA", "ins1")).block();
        service.revoquerParReference(OrigineDroit.INSCRIPTION, "ins1", "désinscription").block();
        assertEquals(0L, service.revoquerParReference(OrigineDroit.INSCRIPTION, "ins1", "désinscription").block());
    }

    @Test
    void uneAutreInstitutionNeLitPasLeCampus() {
        service.accorder(inscription("etudA", "ins1")).block();
        DecisionLecture d = service.verifier(new ContexteUtilisateur("etudA", "instB"), "u2").block();
        assertFalse(d.autorisee());
    }

    @Test
    void laLectureCampusSuitLaPhaseDeLAbonnementSansRevoquerLesDroits() {
        service.accorder(inscription("etudA", "ins1")).block();
        ContexteUtilisateur etudiant = new ContexteUtilisateur("etudA", "instA");

        phases.put("instA", PhaseCampus.LECTURE_SEULE);
        assertTrue(service.verifier(etudiant, "u2").block().autorisee());

        phases.put("instA", PhaseCampus.BLOQUE);
        assertEquals(MotifRefus.CAMPUS_NON_LISIBLE, service.verifier(etudiant, "u2").block().motif());

        // Un renouvellement rétablit l'accès : les droits n'ont jamais été révoqués.
        phases.put("instA", PhaseCampus.ACTIF);
        assertTrue(service.verifier(etudiant, "u2").block().autorisee());
    }

    @Test
    void uneUniteInconnueEstSignalee() {
        assertThrows(UniteInconnueException.class,
                () -> service.verifier(new ContexteUtilisateur("alice", null), "inexistante").block());
    }

    /** Dépôt en mémoire respectant le contrat du port, dont l'unicité qui rend l'octroi idempotent. */
    private static final class MemoireDroits implements DroitAccesRepositoryPort {
        private final Map<UUID, DroitAcces> table = new ConcurrentHashMap<>();

        int taille() {
            return table.size();
        }

        @Override
        public Mono<DroitAcces> enregistrer(DroitAcces droit) {
            return trouverIdempotent(droit.utilisateurId(), droit.cibleType(), droit.cibleId(), droit.origine(), droit.referenceOrigine())
                    .switchIfEmpty(Mono.fromSupplier(() -> {
                        table.put(droit.id(), droit);
                        return droit;
                    }));
        }

        @Override
        public Mono<DroitAcces> trouverIdempotent(String utilisateurId, TypeCible type, String cibleId, OrigineDroit origine, String reference) {
            return Flux.fromIterable(table.values())
                    .filter(d -> d.utilisateurId().equals(utilisateurId) && d.cibleType() == type
                            && d.cibleId().equals(cibleId) && d.origine() == origine && d.referenceOrigine().equals(reference))
                    .next();
        }

        @Override
        public Flux<DroitAcces> droitsActifsPourUnite(String utilisateurId, String uniteId, String coursId) {
            return Flux.fromIterable(table.values())
                    .filter(d -> d.utilisateurId().equals(utilisateurId) && d.etat() == EtatDroit.ACTIF)
                    .filter(d -> (d.cibleType() == TypeCible.UNITE && d.cibleId().equals(uniteId))
                            || (d.cibleType() == TypeCible.COURS && d.cibleId().equals(coursId)));
        }

        @Override
        public Flux<DroitAcces> trouverActifsParReference(OrigineDroit origine, String reference) {
            return Flux.fromIterable(table.values())
                    .filter(d -> d.origine() == origine && d.referenceOrigine().equals(reference) && d.etat() == EtatDroit.ACTIF);
        }

        @Override
        public Flux<DroitAcces> droitsActifsDe(String utilisateurId) {
            return Flux.fromIterable(table.values())
                    .filter(d -> d.utilisateurId().equals(utilisateurId) && d.etat() == EtatDroit.ACTIF);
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
