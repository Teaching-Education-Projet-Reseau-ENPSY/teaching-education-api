package com.yowyob.teachingeducation.catalogue.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class VersionCoursTest {

    private static Unite.Description video(String titre) {
        return new Unite.Description(titre, TypeUnite.VIDEO, true, false, false, 20);
    }

    private static Unite.Description texte(String titre) {
        return new Unite.Description(titre, TypeUnite.TEXTE, true, false, false, null);
    }

    private VersionCours brouillon() {
        return VersionCours.premiere(UUID.randomUUID(), "Réseaux IP", "Introduction", "fr");
    }

    /** Un cours complet : une section, une unité avec contenu. */
    private VersionCours complete() {
        VersionCours v = brouillon().ajouterSection("Bases");
        v = v.ajouterUnite(v.sections().get(0).id(), texte("Rappels"));
        UUID unite = v.sections().get(0).unites().get(0).id();
        return v.definirContenu(unite, Contenu.deTexte("Le modèle OSI…"));
    }

    @Test
    void laPremiereVersionEstUnBrouillonVide() {
        VersionCours v = brouillon();
        assertThat(v.numero()).isEqualTo(1);
        assertThat(v.etat()).isEqualTo(EtatVersion.BROUILLON);
        assertThat(v.sections()).isEmpty();
    }

    @Test
    void lesSectionsSontNumeroteesEtRenumeroteesApresSuppression() {
        VersionCours v = brouillon().ajouterSection("A").ajouterSection("B").ajouterSection("C");
        assertThat(v.sections()).extracting(Section::titre).containsExactly("A", "B", "C");
        assertThat(v.sections()).extracting(Section::ordre).containsExactly(1, 2, 3);

        v = v.supprimerSection(v.sections().get(0).id());
        assertThat(v.sections()).extracting(Section::titre).containsExactly("B", "C");
        assertThat(v.sections()).extracting(Section::ordre).containsExactly(1, 2);
    }

    @Test
    void ondeplaceUneSection() {
        VersionCours v = brouillon().ajouterSection("A").ajouterSection("B").ajouterSection("C");
        v = v.deplacerSection(v.sections().get(2).id(), 1);
        assertThat(v.sections()).extracting(Section::titre).containsExactly("C", "A", "B");
        VersionCours courante = v;
        assertThatThrownBy(() -> courante.deplacerSection(courante.sections().get(0).id(), 4))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void uneUniteTexteOuLienCompteUnElementParDefaut() {
        VersionCours v = brouillon().ajouterSection("S");
        v = v.ajouterUnite(v.sections().get(0).id(), texte("T"));
        assertThat(v.sections().get(0).unites().get(0).nombreElements()).isEqualTo(1);
    }

    @Test
    void seulesLesUnitesFichierSontTelechargeables() {
        VersionCours v = brouillon().ajouterSection("S");
        UUID section = v.sections().get(0).id();
        VersionCours courante = v;
        assertThatThrownBy(() -> courante.ajouterUnite(section,
                new Unite.Description("T", TypeUnite.TEXTE, true, true, false, null)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(v.ajouterUnite(section, new Unite.Description("V", TypeUnite.VIDEO, true, true, false, 10))
                .nombreUnites()).isEqualTo(1);
    }

    @Test
    void unQuizNePeutPasEtreEnApercu() {
        VersionCours v = brouillon().ajouterSection("S");
        UUID section = v.sections().get(0).id();
        assertThatThrownBy(() -> v.ajouterUnite(section,
                new Unite.Description("Q", TypeUnite.QUIZ, true, false, true, 5)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void leContenuDoitCorrespondreAuTypeEtSeRetire() {
        VersionCours v = brouillon().ajouterSection("S");
        v = v.ajouterUnite(v.sections().get(0).id(), video("Intro"));
        UUID unite = v.sections().get(0).unites().get(0).id();
        VersionCours courante = v;

        assertThatThrownBy(() -> courante.definirContenu(unite, Contenu.deTexte("pas un fichier")))
                .isInstanceOf(IllegalArgumentException.class);
        UUID fichier = UUID.randomUUID();
        v = v.definirContenu(unite, Contenu.deFichier(fichier));
        assertThat(v.unite(unite).orElseThrow().contenu().fichierId()).isEqualTo(fichier);
        v = v.definirContenu(unite, null);
        assertThat(v.unite(unite).orElseThrow().contenu()).isNull();
    }

    @Test
    void onNeChangePasLeTypeTantQueLUnitePorteUnContenu() {
        VersionCours v = brouillon().ajouterSection("S");
        v = v.ajouterUnite(v.sections().get(0).id(), video("Intro"));
        UUID unite = v.sections().get(0).unites().get(0).id();
        VersionCours avecContenu = v.definirContenu(unite, Contenu.deFichier(UUID.randomUUID()));

        assertThatThrownBy(() -> avecContenu.modifierUnite(unite, texte("Intro")))
                .isInstanceOfSatisfying(ViolationRegle.class,
                        e -> assertThat(e.code()).isEqualTo("TYPE_INCOMPATIBLE_AVEC_LE_CONTENU"));
    }

    @Test
    void ondeplaceUneUniteVersUneAutreSection() {
        VersionCours v = brouillon().ajouterSection("A").ajouterSection("B");
        UUID a = v.sections().get(0).id();
        UUID b = v.sections().get(1).id();
        v = v.ajouterUnite(a, video("u1")).ajouterUnite(a, video("u2"));
        UUID u1 = v.sections().get(0).unites().get(0).id();

        v = v.deplacerUnite(u1, b, 1);

        assertThat(v.sections().get(0).unites()).extracting(Unite::titre).containsExactly("u2");
        assertThat(v.sections().get(0).unites().get(0).ordre()).isEqualTo(1);
        assertThat(v.sections().get(1).unites()).extracting(Unite::titre).containsExactly("u1");
    }

    @Test
    void ondeplaceUneUniteDansSaSection() {
        VersionCours v = brouillon().ajouterSection("A");
        UUID a = v.sections().get(0).id();
        v = v.ajouterUnite(a, video("u1")).ajouterUnite(a, video("u2")).ajouterUnite(a, video("u3"));
        UUID u3 = v.sections().get(0).unites().get(2).id();

        v = v.deplacerUnite(u3, a, 1);

        assertThat(v.sections().get(0).unites()).extracting(Unite::titre).containsExactly("u3", "u1", "u2");
    }

    @Test
    void unElementInconnuEstIntrouvable() {
        VersionCours v = brouillon().ajouterSection("A");
        assertThatThrownBy(() -> v.renommerSection(UUID.randomUUID(), "X")).isInstanceOf(ElementIntrouvable.class);
        assertThatThrownBy(() -> v.supprimerUnite(UUID.randomUUID())).isInstanceOf(ElementIntrouvable.class);
    }

    @Test
    void unCoursIncompletNePeutPasEtreSoumis() {
        VersionCours v = brouillon().ajouterSection("Vide");
        assertThat(v.elementsManquants()).hasSize(1);
        assertThatThrownBy(v::soumettre).isInstanceOfSatisfying(ViolationRegle.class,
                e -> assertThat(e.code()).isEqualTo("COURS_INCOMPLET"));

        VersionCours sansContenu = v.ajouterUnite(v.sections().get(0).id(), video("Intro"));
        assertThat(sansContenu.elementsManquants()).anyMatch(m -> m.contains("n'a pas de contenu"));
    }

    @Test
    void uneVersionSoumiseOuPublieeEstFigee() {
        VersionCours soumise = complete().soumettre();
        assertThat(soumise.etat()).isEqualTo(EtatVersion.EN_REVUE);
        assertThatThrownBy(() -> soumise.ajouterSection("X")).isInstanceOfSatisfying(ViolationRegle.class,
                e -> assertThat(e.code()).isEqualTo("VERSION_NON_MODIFIABLE"));

        VersionCours publiee = soumise.publier(Instant.now());
        assertThat(publiee.etat()).isEqualTo(EtatVersion.PUBLIE);
        assertThat(publiee.publieeLe()).isNotNull();
        assertThatThrownBy(() -> publiee.decrire("Autre", "", "fr")).isInstanceOf(ViolationRegle.class);
    }

    @Test
    void unRefusExigeUnMotifEtLaVersionRedevientModifiable() {
        VersionCours soumise = complete().soumettre();
        assertThatThrownBy(() -> soumise.refuser("  ")).isInstanceOfSatisfying(ViolationRegle.class,
                e -> assertThat(e.code()).isEqualTo("MOTIF_OBLIGATOIRE"));

        VersionCours refusee = soumise.refuser("Contenu insuffisant");
        assertThat(refusee.etat()).isEqualTo(EtatVersion.REFUSE);
        assertThat(refusee.motifDecision()).isEqualTo("Contenu insuffisant");
        assertThat(refusee.modifiable()).isTrue();
        VersionCours corrigee = refusee.decrire("Réseaux IP (corrigé)", "Introduction", "fr");
        assertThat(corrigee.soumettre().etat()).isEqualTo(EtatVersion.EN_REVUE);
        // une section vide ajoutée pendant la correction empêche la nouvelle soumission
        assertThatThrownBy(() -> refusee.ajouterSection("Vide").soumettre()).isInstanceOfSatisfying(ViolationRegle.class,
                e -> assertThat(e.code()).isEqualTo("COURS_INCOMPLET"));
    }

    @Test
    void uneVersionNonSoumiseNePeutPasEtrePubliee() {
        assertThatThrownBy(() -> complete().publier(Instant.now())).isInstanceOfSatisfying(ViolationRegle.class,
                e -> assertThat(e.code()).isEqualTo("TRANSITION_INTERDITE"));
    }

    @Test
    void laNouvelleVersionReprendLaStructureEtGardeLesIdentifiantsDUnites() {
        VersionCours publiee = complete().soumettre().publier(Instant.now());
        UUID uniteV1 = publiee.sections().get(0).unites().get(0).id();
        UUID sectionV1 = publiee.sections().get(0).id();

        VersionCours v2 = publiee.nouvelleVersion();

        assertThat(v2.numero()).isEqualTo(2);
        assertThat(v2.etat()).isEqualTo(EtatVersion.BROUILLON);
        assertThat(v2.id()).isNotEqualTo(publiee.id());
        assertThat(v2.sections().get(0).id()).isNotEqualTo(sectionV1);
        assertThat(v2.sections().get(0).unites().get(0).id()).isEqualTo(uniteV1);
        assertThat(v2.sections().get(0).unites().get(0).contenu()).isNotNull();
        // modifier v2 ne touche pas v1
        VersionCours modifiee = v2.ajouterSection("Nouveau chapitre");
        assertThat(modifiee.sections()).hasSize(2);
        assertThat(publiee.sections()).hasSize(1);
    }

    @Test
    void ilFautUneVersionPublieeOuRetireeEtAucuneVersionOuverte() {
        assertThatThrownBy(() -> brouillon().nouvelleVersion()).isInstanceOfSatisfying(ViolationRegle.class,
                e -> assertThat(e.code()).isEqualTo("VERSION_DEJA_EN_COURS"));
        VersionCours remplacee = complete().soumettre().publier(Instant.now()).remplacer();
        assertThatThrownBy(remplacee::nouvelleVersion).isInstanceOfSatisfying(ViolationRegle.class,
                e -> assertThat(e.code()).isEqualTo("VERSION_NON_PUBLIEE"));
    }

    @Test
    void unCoursRetirePeutEtreCorrigeDansUneNouvelleVersion() {
        VersionCours retiree = complete().soumettre().publier(Instant.now()).retirer("Contenu litigieux");
        UUID uniteV1 = retiree.sections().get(0).unites().get(0).id();

        VersionCours v2 = retiree.nouvelleVersion();

        assertThat(v2.numero()).isEqualTo(2);
        assertThat(v2.etat()).isEqualTo(EtatVersion.BROUILLON);
        assertThat(v2.motifDecision()).isNull();
        assertThat(v2.sections().get(0).unites().get(0).id()).isEqualTo(uniteV1);
        assertThat(retiree.etat()).isEqualTo(EtatVersion.RETIRE);
        // la version corrigée suit le cycle habituel jusqu'à une nouvelle publication
        assertThat(v2.soumettre().publier(Instant.now()).etat()).isEqualTo(EtatVersion.PUBLIE);
    }

    @Test
    void lesBornesDuTexteSontControlees() {
        assertThatThrownBy(() -> VersionCours.premiere(UUID.randomUUID(), " ", "", "fr"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> VersionCours.premiere(UUID.randomUUID(), "T", "", "francais"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> VersionCours.premiere(UUID.randomUUID(), "x".repeat(VersionCours.TITRE_MAX + 1), "", "fr"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void laListeDeSectionsExposeeEstImmuable() {
        VersionCours v = brouillon().ajouterSection("A");
        List<Section> sections = v.sections();
        assertThatThrownBy(() -> sections.add(Section.nouvelle("pirate"))).isInstanceOf(UnsupportedOperationException.class);
    }
}
