package com.yowyob.teachingeducation.catalogue.adapter.out.acces;

import static org.assertj.core.api.Assertions.assertThat;

import com.yowyob.teachingeducation.acces.application.port.in.LireSuiviInterneUseCase.SuiviUnite;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

/** Règles d'achèvement appliquées à la lecture interne de M8. */
class ProgressionAccesTest {

    private final UUID cours = UUID.randomUUID();
    private final UUID u1 = UUID.randomUUID();
    private final UUID u2 = UUID.randomUUID();
    private final Map<String, SuiviUnite> suivis = new HashMap<>();
    private final ProgressionAcces progression = new ProgressionAcces(
            (utilisateur, unite) -> Mono.justOrEmpty(suivis.get(utilisateur + "/" + unite)));

    private void suivi(String qui, UUID unite, boolean droit, String ratio) {
        suivis.put(qui + "/" + unite, new SuiviUnite(unite.toString(), droit, new BigDecimal(ratio)));
    }

    @Test
    void lesUnitesObligatoiresDoiventToutesEtreTerminees() {
        suivi("a", u1, true, "1");
        assertThat(progression.aTermine("a", cours, Set.of(u1, u2), Set.of(u1, u2)).block()).isFalse();
        suivi("a", u2, false, "0.5");
        assertThat(progression.aTermine("a", cours, Set.of(u1, u2), Set.of(u1, u2)).block()).isFalse();
        suivi("a", u2, false, "1");
        assertThat(progression.aTermine("a", cours, Set.of(u1, u2), Set.of(u1, u2)).block()).isTrue();
    }

    @Test
    void sansUniteObligatoireIlFautUnDroitActifOuUneUniteCommencee() {
        assertThat(progression.aTermine("invente", cours, Set.of(), Set.of(u1, u2)).block()).isFalse();
        suivi("b", u1, false, "0");
        assertThat(progression.aTermine("b", cours, Set.of(), Set.of(u1, u2)).block()).isFalse();
        suivi("b", u2, false, "0.25");
        assertThat(progression.aTermine("b", cours, Set.of(), Set.of(u1, u2)).block()).isTrue();
        suivi("c", u1, true, "0");
        assertThat(progression.aTermine("c", cours, Set.of(), Set.of(u1, u2)).block()).isTrue();
        assertThat(progression.aTermine("c", cours, Set.of(), Set.of()).block()).isFalse();
    }
}
