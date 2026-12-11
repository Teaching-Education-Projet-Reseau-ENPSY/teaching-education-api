package com.yowyob.teachingeducation.vente.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** CU35 : l'offre couvre exactement les unités publiées ; elle est versionnée ; devis d'un article. */
class OffreVendeurTest {

    private static final Instant T0 = Instant.parse("2027-01-10T09:00:00Z");
    private final UUID a = UUID.randomUUID();
    private final UUID b = UUID.randomUUID();
    private final CoursVendable cours = new CoursVendable(UUID.randomUUID(), "vendeur", 1, true, Set.of(a, b));

    @Test
    void lOffreEstVersionnee() {
        OffreVendeur v1 = OffreVendeur.fixer(cours, null,
                List.of(new UniteTarifee(a, 8_000), new UniteTarifee(b, 8_000)), 11_000, T0);
        OffreVendeur v2 = OffreVendeur.fixer(cours, v1,
                List.of(new UniteTarifee(a, 9_000), new UniteTarifee(b, 8_000)), 12_000, T0);

        assertThat(v1.version()).isEqualTo(1);
        assertThat(v2.version()).isEqualTo(2);
        assertThat(v2.couvre(cours)).isTrue();
    }

    @Test
    void chaqueUnitePublieeDoitAvoirUnPrix() {
        assertThatThrownBy(() -> OffreVendeur.fixer(cours, null, List.of(new UniteTarifee(a, 8_000)), 6_000, T0))
                .isInstanceOfSatisfying(OffreInvalideException.class, e ->
                        assertThat(e.codes()).containsExactly(OffreInvalideException.UNITES_DU_COURS));
    }

    @Test
    void uneOffreDevientIncompleteQuandLeCoursGagneUneUnite() {
        OffreVendeur v1 = OffreVendeur.fixer(cours, null,
                List.of(new UniteTarifee(a, 8_000), new UniteTarifee(b, 8_000)), 11_000, T0);
        CoursVendable v2 = new CoursVendable(cours.coursId(), "vendeur", 2, true, Set.of(a, b, UUID.randomUUID()));

        assertThat(v1.couvre(v2)).isFalse();
    }

    @Test
    void uneLigneDeDevisRetientLaVersionDesDroits() {
        OffreVendeur offre = OffreVendeur.fixer(cours, null,
                List.of(new UniteTarifee(a, 8_000), new UniteTarifee(b, 8_000)), 11_000, T0);
        SituationAcheteur awa = new SituationAcheteur("awa", cours.coursId(), Set.of(a), 8_000);

        LigneDevis l = LigneDevis.depuis(cours, offre, awa, Set.of(b), false);

        assertThat(l.prix()).isEqualTo(3_000);
        assertThat(l.complement()).isEqualTo(3_000);
        assertThat(l.empreinteDroits()).isEqualTo(awa.empreinte());
        assertThat(new SituationAcheteur("awa", cours.coursId(), Set.of(a, b), 11_000).empreinte())
                .isNotEqualTo(awa.empreinte());
    }
}
