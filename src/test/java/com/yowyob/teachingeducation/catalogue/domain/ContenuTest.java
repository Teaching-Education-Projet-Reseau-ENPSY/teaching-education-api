package com.yowyob.teachingeducation.catalogue.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class ContenuTest {

    @Test
    void unContenuPorteExactementUneValeur() {
        assertThatThrownBy(() -> new Contenu(null, null, null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Contenu(UUID.randomUUID(), "texte", null)).isInstanceOf(IllegalArgumentException.class);
        assertThat(Contenu.deTexte("  bonjour  ").texte()).isEqualTo("bonjour");
    }

    @Test
    void seulsLesLiensHttpEtHttpsSontAcceptes() {
        assertThat(Contenu.deLien("https://exemple.cm/cours").url()).isEqualTo("https://exemple.cm/cours");
        assertThatThrownBy(() -> Contenu.deLien("javascript:alert(1)")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Contenu.deLien("file:///etc/passwd")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Contenu.deLien("pas une adresse")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void leContenuDoitCorrespondreAuTypeDeLUnite() {
        Contenu.deFichier(UUID.randomUUID()).verifierPour(TypeUnite.VIDEO);
        Contenu.deTexte("t").verifierPour(TypeUnite.TEXTE);
        Contenu.deLien("http://exemple.cm").verifierPour(TypeUnite.LIEN);
        assertThatThrownBy(() -> Contenu.deTexte("t").verifierPour(TypeUnite.VIDEO))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Contenu.deFichier(UUID.randomUUID()).verifierPour(TypeUnite.LIEN))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
