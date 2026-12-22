package com.yowyob.teachingeducation.catalogue.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;

/**
 * Une version d'un cours : son descriptif, ses sections et ses unités. C'est l'agrégat que
 * l'auteur édite ; il est IMMUABLE (chaque opération renvoie une nouvelle instance).
 *
 * <p>Règles essentielles :
 * <ul>
 *   <li>seule une version BROUILLON ou REFUSEE se modifie ; une version publiée est figée, car des
 *       apprenants l'ont payée (RF-CTN-01) : pour la faire évoluer on crée la version suivante,
 *       qui reprend la structure et conserve les identifiants d'unités ;</li>
 *   <li>au plus une version « ouverte » (brouillon, en revue, refusée) par cours ;</li>
 *   <li>l'état d'une version ne change que par les transitions de cette classe.</li>
 * </ul>
 *
 * @param motifDecision motif du dernier refus ou retrait, sinon {@code null}
 * @param publieeLe     date de publication, sinon {@code null}
 * @param categorie     catégorie libre (filtre du catalogue), {@code null} tant que l'auteur ne l'a pas
 *                      donnée ; obligatoire pour soumettre un cours public
 * @param niveau        niveau de la formation ; obligatoire pour soumettre un cours public
 * @param soumiseLe     date de la dernière soumission (ordre des files de revue), effacée au refus
 * @param revision      révision lue en base (verrou optimiste) : un enregistrement fondé sur une
 *                      révision dépassée est refusé (409 {@code MODIFICATION_CONCURRENTE}) ; 0 pour
 *                      une version pas encore enregistrée
 */
public record VersionCours(UUID id, UUID coursId, int numero, EtatVersion etat, String titre, String description,
        String langue, List<Section> sections, String motifDecision, Instant creeLe, Instant publieeLe,
        String categorie, Niveau niveau, Instant soumiseLe, long revision) {

    public static final int TITRE_MAX = 200;
    public static final int DESCRIPTION_MAX = 4000;
    public static final int MOTIF_MAX = 1000;
    public static final int CATEGORIE_MAX = 60;
    // Bornes techniques proposées (borner les réponses et la mémoire) ; à ajuster avec l'équipe.
    public static final int SECTIONS_MAX = 100;
    public static final int UNITES_PAR_SECTION_MAX = 100;
    public static final int UNITES_MAX = 500;

    public VersionCours {
        if (id == null || coursId == null || etat == null || creeLe == null) {
            throw new IllegalArgumentException("Identifiants, état et date de création sont obligatoires.");
        }
        if (numero < 1) {
            throw new IllegalArgumentException("Le numéro de version commence à 1.");
        }
        titre = Textes.obligatoire(titre, TITRE_MAX, "Le titre du cours");
        description = Textes.facultatif(description, DESCRIPTION_MAX, "La description");
        if (langue == null || !langue.matches("[a-z]{2}")) {
            throw new IllegalArgumentException("La langue est un code de deux lettres minuscules (fr, en…).");
        }
        sections = List.copyOf(sections == null ? List.of() : sections);
        categorie = categorie == null || categorie.isBlank() ? null : categorie.strip().replaceAll("\\s+", " ");
        if (categorie != null && categorie.length() > CATEGORIE_MAX) {
            throw new IllegalArgumentException("La catégorie fait au plus " + CATEGORIE_MAX + " caractères.");
        }
    }

    /** Version pas encore enregistrée (révision 0). */
    public VersionCours(UUID id, UUID coursId, int numero, EtatVersion etat, String titre, String description,
            String langue, List<Section> sections, String motifDecision, Instant creeLe, Instant publieeLe) {
        this(id, coursId, numero, etat, titre, description, langue, sections, motifDecision, creeLe, publieeLe, null,
                null, null, 0L);
    }

    /** Première version d'un nouveau cours : un brouillon vide. */
    public static VersionCours premiere(UUID coursId, String titre, String description, String langue) {
        return premiere(coursId, titre, description, langue, null, null);
    }

    public static VersionCours premiere(UUID coursId, String titre, String description, String langue,
            String categorie, Niveau niveau) {
        return new VersionCours(UUID.randomUUID(), coursId, 1, EtatVersion.BROUILLON, titre, description, langue,
                List.of(), null, Instant.now(), null, categorie, niveau, null, 0L);
    }

    public boolean modifiable() {
        return etat.modifiable();
    }

    // ------------------------------------------------------------------ descriptif

    public VersionCours decrire(String nouveauTitre, String nouvelleDescription, String nouvelleLangue) {
        return decrire(nouveauTitre, nouvelleDescription, nouvelleLangue, categorie, niveau);
    }

    public VersionCours decrire(String nouveauTitre, String nouvelleDescription, String nouvelleLangue,
            String nouvelleCategorie, Niveau nouveauNiveau) {
        exigerModifiable();
        return new VersionCours(id, coursId, numero, etat, nouveauTitre, nouvelleDescription, nouvelleLangue, sections,
                motifDecision, creeLe, publieeLe, nouvelleCategorie, nouveauNiveau, soumiseLe, revision);
    }

    // ------------------------------------------------------------------ sections

    public VersionCours ajouterSection(String titreSection) {
        exigerModifiable();
        if (sections.size() >= SECTIONS_MAX) {
            throw new ViolationRegle("TROP_DE_SECTIONS", "Un cours compte au plus " + SECTIONS_MAX + " sections.");
        }
        List<Section> liste = new ArrayList<>(sections);
        liste.add(Section.nouvelle(titreSection));
        return avecSections(renumeroter(liste));
    }

    public VersionCours renommerSection(UUID sectionId, String nouveauTitre) {
        exigerModifiable();
        int i = indexSection(sectionId);
        List<Section> liste = new ArrayList<>(sections);
        liste.set(i, liste.get(i).avecTitre(nouveauTitre));
        return avecSections(liste);
    }

    /** Supprime la section ET ses unités (dans cette version seulement). */
    public VersionCours supprimerSection(UUID sectionId) {
        exigerModifiable();
        int i = indexSection(sectionId);
        List<Section> liste = new ArrayList<>(sections);
        liste.remove(i);
        return avecSections(renumeroter(liste));
    }

    /** @param position nouvelle position, à partir de 1 */
    public VersionCours deplacerSection(UUID sectionId, int position) {
        exigerModifiable();
        int i = indexSection(sectionId);
        verifierPosition(position, sections.size());
        List<Section> liste = new ArrayList<>(sections);
        Section section = liste.remove(i);
        liste.add(position - 1, section);
        return avecSections(renumeroter(liste));
    }

    // ------------------------------------------------------------------ unités

    public VersionCours ajouterUnite(UUID sectionId, Unite.Description description) {
        exigerModifiable();
        int s = indexSection(sectionId);
        Section section = sections.get(s);
        if (section.unites().size() >= UNITES_PAR_SECTION_MAX || nombreUnites() >= UNITES_MAX) {
            throw new ViolationRegle("TROP_D_UNITES", "Limite d'unités atteinte (" + UNITES_PAR_SECTION_MAX
                    + " par section, " + UNITES_MAX + " par cours).");
        }
        List<Unite> unites = new ArrayList<>(section.unites());
        unites.add(Unite.nouvelle(description));
        return remplacerSection(s, section.avecUnites(unites));
    }

    public VersionCours modifierUnite(UUID uniteId, Unite.Description description) {
        exigerModifiable();
        Position p = localiser(uniteId);
        return remplacerUnite(p, sections.get(p.section()).unites().get(p.unite()).decrire(description));
    }

    /** Dépose le contenu d'une unité ; {@code null} le retire. */
    public VersionCours definirContenu(UUID uniteId, Contenu contenu) {
        exigerModifiable();
        Position p = localiser(uniteId);
        return remplacerUnite(p, sections.get(p.section()).unites().get(p.unite()).avecContenu(contenu));
    }

    public VersionCours supprimerUnite(UUID uniteId) {
        exigerModifiable();
        Position p = localiser(uniteId);
        Section section = sections.get(p.section());
        List<Unite> unites = new ArrayList<>(section.unites());
        unites.remove(p.unite());
        return remplacerSection(p.section(), section.avecUnites(unites));
    }

    /** Déplace une unité, dans sa section ou vers une autre ; {@code position} à partir de 1. */
    public VersionCours deplacerUnite(UUID uniteId, UUID sectionCibleId, int position) {
        exigerModifiable();
        Position p = localiser(uniteId);
        int cible = indexSection(sectionCibleId);

        List<Section> liste = new ArrayList<>(sections);
        Section source = liste.get(p.section());
        List<Unite> depuis = new ArrayList<>(source.unites());
        Unite unite = depuis.remove(p.unite());
        liste.set(p.section(), source.avecUnites(depuis));

        Section destination = liste.get(cible);
        List<Unite> vers = new ArrayList<>(destination.unites());
        verifierPosition(position, vers.size() + 1);
        if (cible != p.section() && vers.size() >= UNITES_PAR_SECTION_MAX) {
            throw new ViolationRegle("TROP_D_UNITES", "La section de destination est pleine.");
        }
        vers.add(position - 1, unite);
        liste.set(cible, destination.avecUnites(vers));
        return avecSections(liste);
    }

    public Optional<Unite> unite(UUID uniteId) {
        return sections.stream().flatMap(s -> s.unites().stream()).filter(u -> u.id().equals(uniteId)).findFirst();
    }

    public int nombreUnites() {
        return sections.stream().mapToInt(s -> s.unites().size()).sum();
    }

    // ------------------------------------------------------------------ complétude

    /** Ce qu'il manque pour soumettre la version à la revue ; vide si elle est complète. */
    public List<String> elementsManquants() {
        List<String> manquants = new ArrayList<>();
        if (sections.isEmpty()) {
            manquants.add("Au moins une section est requise.");
        }
        for (Section section : sections) {
            if (section.unites().isEmpty()) {
                manquants.add("La section « " + section.titre() + " » ne contient aucune unité.");
            }
            for (Unite unite : section.unites()) {
                if (unite.contenu() == null) {
                    manquants.add("L'unité « " + unite.titre() + " » n'a pas de contenu.");
                }
            }
        }
        return manquants;
    }

    // ------------------------------------------------------------------ nouvelle version

    /**
     * Version suivante, créée à partir d'une version publiée, ou retirée pour la corriger : mêmes
     * sections et mêmes unités (identifiants d'unités conservés, identifiants de sections recréés),
     * état BROUILLON. Un cours retiré redevient visible seulement quand la nouvelle version est publiée. Les
     * fichiers sont partagés avec la version publiée : pour changer un fichier, l'auteur en
     * téléverse un nouveau, il ne remplace jamais l'ancien.
     */
    public VersionCours nouvelleVersion() {
        if (etat.ouverte()) {
            throw new ViolationRegle("VERSION_DEJA_EN_COURS",
                    "La version " + numero + " est déjà en cours d'édition ou de revue.");
        }
        if (etat != EtatVersion.PUBLIE && etat != EtatVersion.RETIRE) {
            throw new ViolationRegle("VERSION_NON_PUBLIEE",
                    "Seule une version publiée ou retirée peut donner lieu à une nouvelle version.");
        }
        List<Section> copie = sections.stream()
                .map(s -> new Section(UUID.randomUUID(), s.titre(), s.ordre(), s.unites())).toList();
        return new VersionCours(UUID.randomUUID(), coursId, numero + 1, EtatVersion.BROUILLON, titre, description,
                langue, copie, null, Instant.now(), null, categorie, niveau, null, 0L);
    }

    // ------------------------------------------------------------------ transitions (cycle de publication)

    /** BROUILLON ou REFUSE → EN_REVUE, si la version est complète (descriptif non exigé). */
    public VersionCours soumettre() {
        return soumettre(false, Instant.now());
    }

    /**
     * BROUILLON ou REFUSE → EN_REVUE, si la version est complète. Un cours public doit aussi avoir sa
     * catégorie et son niveau : ce sont les filtres du catalogue (TE-09-05).
     */
    public VersionCours soumettre(boolean descriptifExige, Instant maintenant) {
        exigerModifiable();
        List<String> manquants = new ArrayList<>(elementsManquants());
        if (descriptifExige && categorie == null) {
            manquants.add("La catégorie est requise pour un cours public.");
        }
        if (descriptifExige && niveau == null) {
            manquants.add("Le niveau est requis pour un cours public.");
        }
        if (!manquants.isEmpty()) {
            throw new ViolationRegle("COURS_INCOMPLET", "Le cours est incomplet : " + String.join(" ", manquants));
        }
        return avecEtat(EtatVersion.EN_REVUE, null, null, maintenant);
    }

    /** EN_REVUE → PUBLIE. */
    public VersionCours publier(Instant maintenant) {
        exigerEtat(EtatVersion.EN_REVUE);
        return avecEtat(EtatVersion.PUBLIE, null, maintenant, soumiseLe);
    }

    /** EN_REVUE → REFUSE, avec motif ; l'auteur corrige puis soumet de nouveau. */
    public VersionCours refuser(String motif) {
        exigerEtat(EtatVersion.EN_REVUE);
        return avecEtat(EtatVersion.REFUSE, motifObligatoire(motif), null, null);
    }

    /** PUBLIE → RETIRE, avec motif ; les détenteurs gardent la version qu'ils ont payée. */
    public VersionCours retirer(String motif) {
        exigerEtat(EtatVersion.PUBLIE);
        return avecEtat(EtatVersion.RETIRE, motifObligatoire(motif), publieeLe, soumiseLe);
    }

    /** PUBLIE → REMPLACEE : une version plus récente vient d'être publiée. */
    public VersionCours remplacer() {
        exigerEtat(EtatVersion.PUBLIE);
        return avecEtat(EtatVersion.REMPLACEE, null, publieeLe, soumiseLe);
    }

    // ------------------------------------------------------------------ interne

    private void exigerModifiable() {
        if (!modifiable()) {
            throw new ViolationRegle("VERSION_NON_MODIFIABLE", "La version " + numero + " est " + etat
                    + " : elle n'est plus modifiable. Créez une nouvelle version pour la faire évoluer.");
        }
    }

    private void exigerEtat(EtatVersion attendu) {
        if (etat != attendu) {
            throw new ViolationRegle("TRANSITION_INTERDITE",
                    "Transition impossible : la version est " + etat + " au lieu de " + attendu + ".");
        }
    }

    private static String motifObligatoire(String motif) {
        if (motif == null || motif.isBlank()) {
            throw new ViolationRegle("MOTIF_OBLIGATOIRE", "Un motif est obligatoire.");
        }
        return Textes.obligatoire(motif, MOTIF_MAX, "Le motif");
    }

    private VersionCours avecEtat(EtatVersion nouvelEtat, String motif, Instant publiee, Instant soumise) {
        return new VersionCours(id, coursId, numero, nouvelEtat, titre, description, langue, sections, motif, creeLe,
                publiee, categorie, niveau, soumise, revision);
    }

    private VersionCours avecSections(List<Section> nouvelles) {
        return new VersionCours(id, coursId, numero, etat, titre, description, langue, nouvelles, motifDecision,
                creeLe, publieeLe, categorie, niveau, soumiseLe, revision);
    }

    private VersionCours remplacerSection(int index, Section section) {
        List<Section> liste = new ArrayList<>(sections);
        liste.set(index, section);
        return avecSections(liste);
    }

    private VersionCours remplacerUnite(Position p, Unite unite) {
        Section section = sections.get(p.section());
        List<Unite> unites = new ArrayList<>(section.unites());
        unites.set(p.unite(), unite);
        return remplacerSection(p.section(), section.avecUnites(unites));
    }

    private static List<Section> renumeroter(List<Section> liste) {
        return IntStream.range(0, liste.size()).mapToObj(i -> liste.get(i).avecOrdre(i + 1)).toList();
    }

    private static void verifierPosition(int position, int max) {
        if (position < 1 || position > max) {
            throw new IllegalArgumentException("La position doit être comprise entre 1 et " + max + ".");
        }
    }

    private int indexSection(UUID sectionId) {
        for (int i = 0; i < sections.size(); i++) {
            if (sections.get(i).id().equals(sectionId)) {
                return i;
            }
        }
        throw new ElementIntrouvable("Section introuvable.");
    }

    private Position localiser(UUID uniteId) {
        for (int s = 0; s < sections.size(); s++) {
            List<Unite> unites = sections.get(s).unites();
            for (int u = 0; u < unites.size(); u++) {
                if (unites.get(u).id().equals(uniteId)) {
                    return new Position(s, u);
                }
            }
        }
        throw new ElementIntrouvable("Unité introuvable.");
    }

    private record Position(int section, int unite) {
    }
}
