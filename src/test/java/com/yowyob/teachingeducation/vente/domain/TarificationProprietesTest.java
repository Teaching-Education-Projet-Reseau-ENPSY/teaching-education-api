package com.yowyob.teachingeducation.vente.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Tests de propriétés T1 à T6 (modèle mathématique, § 8.2) : des milliers d'offres valides,
 * d'ensembles d'unités et de suites d'achats tirés au hasard. La graine est fixée pour que tout
 * échec soit rejouable ; elle figure dans le message d'erreur.
 */
class TarificationProprietesTest {

    private static final int ESSAIS = 3_000;
    private static final long GRAINE = 20_261_211L;

    private final Random hasard = new Random(GRAINE);

    /** Offre valide aléatoire : 1 à 6 unités, prix 0 à 10 000 (quelques gratuites), P dans [max(⌈S/2⌉, max p_i) ; S]. */
    private Offre offreAleatoire() {
        while (true) {
            int n = 1 + hasard.nextInt(6);
            List<UniteTarifee> unites = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                long prix = hasard.nextInt(5) == 0 ? 0 : 1 + hasard.nextInt(10_000);
                unites.add(new UniteTarifee(UUID.randomUUID(), prix));
            }
            long s = unites.stream().mapToLong(UniteTarifee::prixBase).sum();
            if (s == 0) {
                continue;
            }
            long max = unites.stream().mapToLong(UniteTarifee::prixBase).max().orElseThrow();
            long min = Math.max((s + 1) / 2, max);
            long p = min + (long) (hasard.nextDouble() * (s - min + 1));
            return new Offre(UUID.randomUUID(), unites, Math.min(p, s));
        }
    }

    /** Même cours (mêmes unités), autres prix valides : simule un changement de prix du vendeur. */
    private Offre nouveauxPrix(Offre offre) {
        while (true) {
            Offre autre = offreAleatoire();
            if (autre.unites().size() < offre.unites().size()) {
                continue;
            }
            List<UniteTarifee> unites = new ArrayList<>();
            for (int i = 0; i < offre.unites().size(); i++) {
                unites.add(new UniteTarifee(offre.unites().get(i).uniteId(), autre.unites().get(i).prixBase()));
            }
            long s = unites.stream().mapToLong(UniteTarifee::prixBase).sum();
            long max = unites.stream().mapToLong(UniteTarifee::prixBase).max().orElseThrow();
            if (s == 0) {
                continue;
            }
            long min = Math.max((s + 1) / 2, max);
            return new Offre(offre.coursId(), unites, min + (long) (hasard.nextDouble() * (s - min + 1)));
        }
    }

    private Set<UUID> sousEnsemble(Offre offre) {
        Set<UUID> x = new HashSet<>();
        for (UniteTarifee u : offre.unites()) {
            if (hasard.nextBoolean()) {
                x.add(u.uniteId());
            }
        }
        return x;
    }

    /** Achète toutes les unités de {@code cible} dans un ordre et un découpage aléatoires ; renvoie le total payé. */
    private long acheterAuHasard(Offre offre, Set<UUID> cible, Set<UUID> detenues, long dejaPaye) {
        List<UUID> ordre = new ArrayList<>(cible);
        ordre.removeAll(detenues);
        Collections.shuffle(ordre, hasard);
        Set<UUID> x = new HashSet<>(detenues);
        long d = dejaPaye;
        int i = 0;
        while (i < ordre.size()) {
            int taille = 1 + hasard.nextInt(ordre.size() - i);
            Set<UUID> panier = new HashSet<>(ordre.subList(i, i + taille));
            long prix = Tarification.devis(offre, x, d, panier).prix();
            d += prix;
            x.addAll(panier);
            i += taille;
        }
        return d;
    }

    private String contexte(int essai, Offre offre) {
        return "graine " + GRAINE + ", essai " + essai + ", offre " + offre;
    }

    @Test
    void t1UneUniteSeuleCouteSonPrixDeBase() {
        for (int k = 0; k < ESSAIS; k++) {
            Offre offre = offreAleatoire();
            for (UniteTarifee u : offre.unites()) {
                assertThat(Tarification.devis(offre, Set.of(), 0, Set.of(u.uniteId())).prix())
                        .as(contexte(k, offre)).isEqualTo(u.prixBase());
            }
        }
    }

    @Test
    void t2AucunAchatNAUnPrixNegatifEtLaValeurCroit() {
        for (int k = 0; k < ESSAIS; k++) {
            Offre offre = offreAleatoire();
            Set<UUID> x = sousEnsemble(offre);
            Set<UUID> y = new HashSet<>(x);
            y.addAll(sousEnsemble(offre));
            assertThat(offre.valeurFacturable(x)).as(contexte(k, offre))
                    .isLessThanOrEqualTo(offre.valeurFacturable(y));

            Set<UUID> panier = new HashSet<>(y);
            panier.removeAll(x);
            assertThat(Tarification.devis(offre, x, offre.valeurFacturable(x), panier).prix())
                    .as(contexte(k, offre)).isGreaterThanOrEqualTo(0);
        }
    }

    @Test
    void t3LeTotalNeDepassePJamaisEtLeCoursCompletCouteExactementP() {
        for (int k = 0; k < ESSAIS; k++) {
            Offre offre = offreAleatoire();
            Set<UUID> x = sousEnsemble(offre);
            long valeur = offre.valeurFacturable(x);
            assertThat(valeur).as(contexte(k, offre)).isLessThanOrEqualTo(offre.prixComplet());
            assertThat(Tarification.complementCoursComplet(offre, x, valeur)).as(contexte(k, offre))
                    .isEqualTo(offre.prixComplet() - valeur);

            assertThat(offre.valeurFacturable(offre.idsUnites())).as(contexte(k, offre))
                    .isEqualTo(offre.prixComplet());
            assertThat(acheterAuHasard(offre, offre.idsUnites(), Set.of(), 0)).as(contexte(k, offre))
                    .isEqualTo(offre.prixComplet());
        }
    }

    @Test
    void t4LeTotalNeDependNiDeLOrdreNiDuDecoupage() {
        for (int k = 0; k < ESSAIS; k++) {
            Offre offre = offreAleatoire();
            Set<UUID> cible = sousEnsemble(offre);
            long attendu = offre.valeurFacturable(cible);
            for (int tirage = 0; tirage < 3; tirage++) {
                assertThat(acheterAuHasard(offre, cible, Set.of(), 0)).as(contexte(k, offre)).isEqualTo(attendu);
            }
        }
    }

    @Test
    void t5UneCommandeCouteAuPlusLaSommeDesPrixDeBase() {
        for (int k = 0; k < ESSAIS; k++) {
            Offre offre = offreAleatoire();
            Set<UUID> x = sousEnsemble(offre);
            Set<UUID> panier = new HashSet<>(offre.idsUnites());
            panier.removeAll(x);
            panier.removeIf(id -> hasard.nextBoolean());
            Devis devis = Tarification.devis(offre, x, offre.valeurFacturable(x), panier);
            assertThat(devis.prix()).as(contexte(k, offre)).isLessThanOrEqualTo(devis.sommePrixBase());
            assertThat(devis.economie()).as(contexte(k, offre)).isEqualTo(devis.sommePrixBase() - devis.prix());
        }
    }

    @Test
    void t6AucuneSommeNEstDueALApprenantMemeApresUnChangementDePrix() {
        for (int k = 0; k < ESSAIS; k++) {
            Offre avant = offreAleatoire();
            Set<UUID> x = sousEnsemble(avant);
            long d = acheterAuHasard(avant, x, Set.of(), 0);

            Offre apres = nouveauxPrix(avant);
            Set<UUID> panier = new HashSet<>(apres.idsUnites());
            panier.removeAll(x);
            panier.removeIf(id -> hasard.nextBoolean());
            Devis devis = Tarification.devis(apres, x, d, panier);

            assertThat(devis.prix()).as(contexte(k, apres)).isGreaterThanOrEqualTo(0);
            assertThat(devis.complement()).as(contexte(k, apres)).isGreaterThanOrEqualTo(0);
            // Les unités déjà détenues ne sont jamais payées une seconde fois.
            Set<UUID> union = new HashSet<>(x);
            union.addAll(panier);
            assertThat(devis.prix()).as(contexte(k, apres))
                    .isLessThanOrEqualTo(Math.max(0, apres.valeurFacturable(union) - apres.valeurFacturable(x)));
            // Après la suite d'achats, le total payé reste plafonné par le plus haut prix complet connu.
            assertThat(d + devis.prix() + Tarification.devis(apres, union, d + devis.prix(), Set.of()).complement())
                    .as(contexte(k, apres))
                    .isLessThanOrEqualTo(Math.max(avant.prixComplet(), apres.prixComplet()));
        }
    }
}
