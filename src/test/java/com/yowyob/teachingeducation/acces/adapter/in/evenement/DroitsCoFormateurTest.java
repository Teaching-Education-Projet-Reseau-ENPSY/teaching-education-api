package com.yowyob.teachingeducation.acces.adapter.in.evenement;

import static org.assertj.core.api.Assertions.assertThat;

import com.yowyob.teachingeducation.acces.application.port.in.AccorderDroitUseCase.AccorderDroitCommande;
import com.yowyob.teachingeducation.acces.domain.OrigineDroit;
import com.yowyob.teachingeducation.acces.domain.TypeCible;
import com.yowyob.teachingeducation.shared.evenement.EvenementRecu;
import java.lang.reflect.Constructor;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;
import tools.jackson.databind.json.JsonMapper;

class DroitsCoFormateurTest {

    private static final UUID ATTRIBUTION = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
    private static final UUID COURS = UUID.fromString("00000000-0000-0000-0000-0000000000c1");
    private static final UUID INSTITUTION = UUID.fromString("00000000-0000-0000-0000-0000000000b1");

    private final JsonMapper json = JsonMapper.builder().build();
    private final List<AccorderDroitCommande> accordes = new ArrayList<>();
    private final List<String> revocations = new ArrayList<>();

    private final DroitsCoFormateur abonne = new DroitsCoFormateur(
            commande -> {
                accordes.add(commande);
                return Mono.empty();
            },
            new RevocationsEnregistrees(revocations));

    @Test
    void lAttributionAccordeUnDroitSurLeCoursEntierAvecLaReferenceDeLAttribution() throws Exception {
        String charge = "{\"attributionId\":\"" + ATTRIBUTION + "\",\"coursId\":\"" + COURS
                + "\",\"institutionId\":\"" + INSTITUTION + "\",\"coFormateurId\":\"formateur-2\","
                + "\"attribueLe\":\"2027-02-01T10:00:00Z\"}";

        abonne.traiter(evenement(DroitsCoFormateur.ATTRIBUE, charge)).block();

        assertThat(accordes).hasSize(1);
        AccorderDroitCommande c = accordes.get(0);
        assertThat(c.utilisateurId()).isEqualTo("formateur-2");
        assertThat(c.cibleType()).isEqualTo(TypeCible.COURS);
        assertThat(c.cibleId()).isEqualTo(COURS.toString());
        assertThat(c.institutionId()).isEqualTo(INSTITUTION);
        assertThat(c.origine()).isEqualTo(OrigineDroit.CO_FORMATEUR);
        assertThat(c.referenceOrigine()).isEqualTo("attribution:" + ATTRIBUTION);
        assertThat(c.debut()).isEqualTo(Instant.parse("2027-02-01T10:00:00Z"));
        assertThat(revocations).isEmpty();
    }

    @Test
    void leRetraitRevoqueLesDroitsDeLAttributionAvecLeMotif() throws Exception {
        String charge = "{\"attributionId\":\"" + ATTRIBUTION + "\",\"coursId\":\"" + COURS
                + "\",\"institutionId\":\"" + INSTITUTION + "\",\"coFormateurId\":\"formateur-2\","
                + "\"motif\":\"fin de mission\"}";

        abonne.traiter(evenement(DroitsCoFormateur.RETIRE, charge)).block();

        assertThat(accordes).isEmpty();
        assertThat(revocations).containsExactly(
                "CO_FORMATEUR|attribution:" + ATTRIBUTION + "|co-formateur retiré (fin de mission)");
    }

    @Test
    void leRetraitSansMotifGardeUnMotifLisible() throws Exception {
        String charge = "{\"attributionId\":\"" + ATTRIBUTION + "\",\"coursId\":\"" + COURS
                + "\",\"institutionId\":\"" + INSTITUTION + "\",\"coFormateurId\":\"formateur-2\"}";

        abonne.traiter(evenement(DroitsCoFormateur.RETIRE, charge)).block();

        assertThat(revocations).containsExactly("CO_FORMATEUR|attribution:" + ATTRIBUTION + "|co-formateur retiré");
    }

    private EvenementRecu evenement(String type, String chargeJson) throws Exception {
        Constructor<EvenementRecu> ctor = EvenementRecu.class.getDeclaredConstructor(
                UUID.class, String.class, String.class, UUID.class, String.class, Instant.class, JsonMapper.class);
        ctor.setAccessible(true);
        return ctor.newInstance(UUID.randomUUID(), type, "cle:" + type, INSTITUTION, chargeJson, Instant.now(), json);
    }

    private record RevocationsEnregistrees(List<String> journal)
            implements com.yowyob.teachingeducation.acces.application.port.in.RevoquerDroitUseCase {

        @Override
        public Mono<Long> revoquerParReference(OrigineDroit origine, String reference, String motif) {
            journal.add(origine + "|" + reference + "|" + motif);
            return Mono.just(1L);
        }

        @Override
        public Mono<Long> revoquerParReferenceEtCibles(OrigineDroit origine, String reference,
                java.util.Collection<Cible> cibles, String motif) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Mono<Long> revoquerTousLesDroits(String utilisateurId, String motif) {
            throw new UnsupportedOperationException();
        }
    }
}
