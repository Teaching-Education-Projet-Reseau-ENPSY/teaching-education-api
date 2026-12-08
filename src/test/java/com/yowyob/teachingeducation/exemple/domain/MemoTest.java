package com.yowyob.teachingeducation.exemple.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class MemoTest {

    private final UUID institution = UUID.randomUUID();

    @Test
    void unNouveauMemoEstNettoyeEtRattacheASonInstitution() {
        Memo memo = Memo.nouveau(institution, "  Réunion  ", null, "u1");

        assertThat(memo.titre()).isEqualTo("Réunion");
        assertThat(memo.contenu()).isEmpty();
        assertThat(memo.institutionId()).isEqualTo(institution);
        assertThat(memo.estDe("u1")).isTrue();
        assertThat(memo.estDe("u2")).isFalse();
    }

    @Test
    void leTitreEstObligatoireEtBorne() {
        assertThatThrownBy(() -> Memo.nouveau(institution, " ", "", "u1"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Memo.nouveau(institution, "x".repeat(Memo.TITRE_MAX + 1), "", "u1"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void unMemoSansInstitutionEstImpossible() {
        assertThatThrownBy(() -> Memo.nouveau(null, "Titre", "", "u1"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
