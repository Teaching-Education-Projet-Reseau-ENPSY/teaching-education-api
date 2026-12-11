package com.yowyob.teachingeducation.shared.evenement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.Test;

class EvenementAPublierTest {

    @Test
    void unTypeSuitLeFormatModuleObjetFait() {
        assertThat(EvenementAPublier.de("vente.paiement.confirme", "paiement-confirme:1", null, Map.of()).type())
                .isEqualTo("vente.paiement.confirme");
        assertThatThrownBy(() -> EvenementAPublier.de("PaiementConfirme", "k", null, Map.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> EvenementAPublier.de("vente.paiement", "k", null, Map.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void laCleDIdempotenceEtLaChargeSontObligatoires() {
        assertThatThrownBy(() -> EvenementAPublier.de("vente.paiement.confirme", " ", null, Map.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> EvenementAPublier.de("vente.paiement.confirme", "k", null, null))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void leDelaiEntreDeuxEssaisDoubleEtEstPlafonne() {
        assertThat(RelaisEvenements.delai(1)).isEqualTo(Duration.ofSeconds(5));
        assertThat(RelaisEvenements.delai(2)).isEqualTo(Duration.ofSeconds(10));
        assertThat(RelaisEvenements.delai(4)).isEqualTo(Duration.ofSeconds(40));
        assertThat(RelaisEvenements.delai(30)).isEqualTo(Duration.ofHours(1));
    }
}
