package com.yowyob.teachingeducation.acces.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class ProgressionTest {

    private static BigDecimal d(String v) {
        return new BigDecimal(v);
    }

    @Test
    void uneUniteVierge() {
        ProgressionUnite p = ProgressionUnite.vide(10);
        assertEquals(0, p.elementsConsommes());
        assertEquals(0, p.ratio().compareTo(BigDecimal.ZERO));
    }

    @Test
    void relireUneMemePageNeLaCompteQuUneFois() {
        ProgressionUnite p = ProgressionUnite.vide(10).avecElements(List.of(1, 2, 3)).avecElements(List.of(3, 3, 2));
        assertEquals(3, p.elementsConsommes());
        assertEquals(0, p.ratio().compareTo(d("0.3")));
    }

    @Test
    void unElementHorsDeLUniteEstRefuse() {
        ProgressionUnite p = ProgressionUnite.vide(5);
        assertThrows(IllegalArgumentException.class, () -> p.avecElements(List.of(0)));
        assertThrows(IllegalArgumentException.class, () -> p.avecElements(List.of(6)));
        assertThrows(IllegalArgumentException.class, () -> p.avecElements(List.of()));
    }

    @Test
    void unLienOuUnFichierEstUnSeulElement() {
        ProgressionUnite p = ProgressionUnite.vide(1).avecElements(List.of(1));
        assertEquals(0, p.ratio().compareTo(BigDecimal.ONE));
    }

    @Test
    void unTelechargementAccepteVautCentPourCent() {
        ProgressionUnite p = ProgressionUnite.vide(20).avecElements(List.of(1)).apresTelechargement();
        assertEquals(20, p.elementsConsommes());
        assertEquals(0, p.ratio().compareTo(BigDecimal.ONE));
    }

    @Test
    void exemple73DuModeleVaut20Pourcent() {
        // A : 8000 XAF, PDF de 40 pages dont 4 lues (10 %) ; C : 1000 XAF, vidéo de 20 minutes toutes vues.
        ProgressionUnite a = ProgressionUnite.vide(40).avecElements(List.of(1, 2, 3, 4));
        ProgressionUnite c = ProgressionUnite.vide(20)
                .avecElements(java.util.stream.IntStream.rangeClosed(1, 20).boxed().toList());
        BigDecimal r = CalculProgression.moyennePonderee(List.of(
                new UniteProgressee(8000, a.ratio()), new UniteProgressee(1000, c.ratio())));
        assertEquals(0, r.compareTo(d("0.2")));
        // Une moyenne simple aurait donné 55 %.
        assertEquals(0, a.ratio().add(c.ratio()).divide(d("2")).compareTo(d("0.55")));
    }

    @Test
    void lesUnitesGratuitesDonnentUneMoyenneSimple() {
        BigDecimal r = CalculProgression.moyennePonderee(List.of(
                new UniteProgressee(0, BigDecimal.ONE), new UniteProgressee(0, BigDecimal.ZERO)));
        assertEquals(0, r.compareTo(d("0.5")));
    }

    @Test
    void unEnsembleVideVautZero() {
        assertEquals(0, CalculProgression.moyennePonderee(List.of()).signum());
    }

    @Test
    void uneUniteGratuiteNePeseRienDansUnAchatPayant() {
        BigDecimal r = CalculProgression.moyennePonderee(List.of(
                new UniteProgressee(0, BigDecimal.ZERO), new UniteProgressee(1000, BigDecimal.ONE)));
        assertEquals(0, r.compareTo(BigDecimal.ONE));
    }

    @Test
    void uneProgressionHorsDeZeroUnEstRefusee() {
        assertThrows(IllegalArgumentException.class, () -> new UniteProgressee(1, d("1.1")));
        assertThrows(IllegalArgumentException.class, () -> new UniteProgressee(-1, BigDecimal.ZERO));
        assertTrue(true);
    }
}
