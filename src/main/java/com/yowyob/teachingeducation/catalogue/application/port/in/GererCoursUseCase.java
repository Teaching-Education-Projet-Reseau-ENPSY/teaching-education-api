package com.yowyob.teachingeducation.catalogue.application.port.in;

import com.yowyob.teachingeducation.catalogue.domain.Cours;
import com.yowyob.teachingeducation.catalogue.domain.Decision;
import com.yowyob.teachingeducation.catalogue.domain.FiltreEdition;
import com.yowyob.teachingeducation.catalogue.domain.ModeDiffusion;
import com.yowyob.teachingeducation.catalogue.domain.Niveau;
import com.yowyob.teachingeducation.catalogue.domain.ResumeCours;
import com.yowyob.teachingeducation.catalogue.domain.TypeUnite;
import com.yowyob.teachingeducation.catalogue.domain.VersionCours;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * Création et édition d'un cours par son auteur : descriptif, sections, unités, contenus, versions.
 *
 * <p>Aucun paramètre ne désigne l'utilisateur ni l'institution : le service les tire du contexte
 * vérifié de la requête.
 *
 * <ul>
 *   <li>cours PUBLIC : seul son auteur le voit et le modifie (un autre utilisateur reçoit 404) ;</li>
 *   <li>cours PRIVE_CAMPUS : formateur ou administrateur de l'institution, en-tête
 *       {@code X-Institution-Id} ; modifié par son auteur ou un administrateur ; hors de son
 *       institution, il est introuvable (404).</li>
 * </ul>
 *
 * Toute modification porte sur la DERNIÈRE version du cours ; elle est refusée (422
 * {@code VERSION_NON_MODIFIABLE}) si cette version est en revue ou publiée.
 */
public interface GererCoursUseCase {

    /** Crée le cours et sa version 1 (brouillon). */
    Mono<CoursDetail> creer(CreerCoursCommande commande);

    /** « Mes cours » : les cours PUBLICS de l'utilisateur courant, chacun avec sa dernière version. */
    Mono<PageReponse<ResumeCours>> mesCours(FiltreEdition filtre, PageDemandee page);

    /**
     * Cours privés de l'institution courante ({@code X-Institution-Id}), chacun avec sa dernière
     * version : tous pour un administrateur, les siens pour un formateur.
     */
    Mono<PageReponse<ResumeCours>> coursDuCampus(FiltreEdition filtre, PageDemandee page);

    /**
     * Historique de revue du cours (soumissions et décisions), du plus récent au plus ancien : pour
     * l'auteur, ou un administrateur du campus pour un cours de campus.
     */
    Mono<PageReponse<Decision>> decisions(UUID coursId, PageDemandee page);

    /** @param numeroVersion version voulue, ou {@code null} pour la dernière */
    Mono<CoursDetail> consulter(UUID coursId, Integer numeroVersion);

    Mono<CoursDetail> decrire(UUID coursId, DescriptifCommande commande);

    /** Gratuit ↔ payant, tant que le cours n'a pas quitté sa première version modifiable. */
    Mono<CoursDetail> changerDiffusion(UUID coursId, ModeDiffusion diffusion);

    Mono<CoursDetail> ajouterSection(UUID coursId, String titre);

    Mono<CoursDetail> renommerSection(UUID coursId, UUID sectionId, String titre);

    Mono<CoursDetail> deplacerSection(UUID coursId, UUID sectionId, int position);

    Mono<CoursDetail> supprimerSection(UUID coursId, UUID sectionId);

    Mono<CoursDetail> ajouterUnite(UUID coursId, UUID sectionId, UniteCommande commande);

    Mono<CoursDetail> modifierUnite(UUID coursId, UUID uniteId, UniteCommande commande);

    Mono<CoursDetail> deplacerUnite(UUID coursId, UUID uniteId, UUID sectionId, int position);

    Mono<CoursDetail> supprimerUnite(UUID coursId, UUID uniteId);

    /**
     * Dépose (ou remplace) le contenu d'une unité : fichier, texte ou lien selon son type. Un fichier
     * est désigné par son identifiant chez M9 ; il doit appartenir à celui qui le dépose (422
     * {@code FICHIER_REFUSE} sinon) et au périmètre du cours (public, ou l'institution du cours).
     */
    Mono<CoursDetail> definirContenu(UUID coursId, UUID uniteId, ContenuCommande commande);

    Mono<CoursDetail> retirerContenu(UUID coursId, UUID uniteId);

    /**
     * Soumet la dernière version à la revue (elle doit être complète : au moins une section, chaque
     * section avec des unités, chaque unité avec son contenu). Elle n'est plus modifiable ensuite.
     */
    Mono<CoursDetail> soumettre(UUID coursId);

    /** Crée la version suivante d'un cours dont la dernière version est publiée. */
    Mono<CoursDetail> creerNouvelleVersion(UUID coursId);

    record CoursDetail(Cours cours, VersionCours version) {
    }

    /** {@code categorie} et {@code niveau} : facultatifs au brouillon, exigés à la soumission d'un cours public. */
    record CreerCoursCommande(String titre, String description, String langue, ModeDiffusion diffusion,
            String categorie, Niveau niveau) {

        public CreerCoursCommande(String titre, String description, String langue, ModeDiffusion diffusion) {
            this(titre, description, langue, diffusion, null, null);
        }
    }

    record DescriptifCommande(String titre, String description, String langue, String categorie, Niveau niveau) {

        public DescriptifCommande(String titre, String description, String langue) {
            this(titre, description, langue, null, null);
        }
    }

    record UniteCommande(String titre, TypeUnite type, boolean obligatoire, boolean telechargeable, boolean apercu,
            Integer nombreElements) {
    }

    /** Exactement une des trois valeurs, selon le type de l'unité. */
    record ContenuCommande(UUID fichierId, String texte, String url) {
    }
}
