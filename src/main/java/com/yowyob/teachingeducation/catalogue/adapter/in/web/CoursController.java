package com.yowyob.teachingeducation.catalogue.adapter.in.web;

import com.yowyob.teachingeducation.catalogue.application.port.in.GererCoursUseCase;
import com.yowyob.teachingeducation.catalogue.application.port.in.GererCoursUseCase.ContenuCommande;
import com.yowyob.teachingeducation.catalogue.application.port.in.GererCoursUseCase.CreerCoursCommande;
import com.yowyob.teachingeducation.catalogue.application.port.in.GererCoursUseCase.DescriptifCommande;
import com.yowyob.teachingeducation.catalogue.application.port.in.GererCoursUseCase.UniteCommande;
import com.yowyob.teachingeducation.catalogue.application.port.in.LireContenusUseCase;
import com.yowyob.teachingeducation.catalogue.domain.EtatVersion;
import com.yowyob.teachingeducation.catalogue.domain.FiltreEdition;
import com.yowyob.teachingeducation.catalogue.domain.ModeDiffusion;
import com.yowyob.teachingeducation.catalogue.domain.Niveau;
import com.yowyob.teachingeducation.catalogue.domain.Section;
import com.yowyob.teachingeducation.catalogue.domain.TypeUnite;
import com.yowyob.teachingeducation.catalogue.domain.Unite;
import com.yowyob.teachingeducation.catalogue.domain.VersionCours;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/**
 * Édition d'un cours par son auteur. Contrôleur mince : forme de la requête, conversion,
 * délégation. Les droits et les règles sont dans le service et le domaine.
 *
 * <p>Toutes les routes exigent un jeton. Pour un cours PRIVE_CAMPUS, l'en-tête
 * {@code X-Institution-Id} est aussi requis ; un cours public n'en a pas besoin.
 */
@RestController
@RequestMapping("/api/catalogue/cours")
@Tag(name = "Catalogue — édition", description = "Cours, sections, unités, contenus et versions (auteur)")
public class CoursController {

    private final GererCoursUseCase cours;
    private final LireContenusUseCase contenus;

    public CoursController(GererCoursUseCase cours, LireContenusUseCase contenus) {
        this.cours = cours;
        this.contenus = contenus;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Créer un cours (version 1, brouillon). PRIVE_CAMPUS : formateur ou administrateur + X-Institution-Id")
    public Mono<CoursReponse> creer(@Valid @RequestBody CreerCoursRequete r) {
        return cours.creer(new CreerCoursCommande(r.titre(), r.description(), langue(r.langue()), r.diffusion(),
                        r.categorie(), r.niveau()))
                .map(CoursReponse::de);
    }

    @GetMapping
    @Operation(summary = "Mes cours publics, chacun avec sa dernière version, filtrables par état et diffusion "
            + "(cours de campus : /api/catalogue/campus/cours)")
    public Mono<PageReponse<ResumeReponse.Edition>> mesCours(@RequestParam(required = false) EtatVersion etat,
            @RequestParam(required = false) ModeDiffusion diffusion,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer taille) {
        return cours.mesCours(new FiltreEdition(etat, diffusion), PageDemandee.de(page, taille))
                .map(p -> p.map(ResumeReponse.Edition::de));
    }

    @GetMapping("/{coursId}/decisions")
    @Operation(summary = "Historique de revue du cours (soumissions, publications, refus, retraits), le plus récent d'abord")
    public Mono<PageReponse<DecisionReponse>> decisions(@PathVariable UUID coursId,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer taille) {
        return cours.decisions(coursId, PageDemandee.de(page, taille)).map(p -> p.map(DecisionReponse::de));
    }

    @GetMapping("/{coursId}")
    @Operation(summary = "Consulter un cours (dernière version, ou ?version=n), avec un lien de lecture de 15 minutes "
            + "par fichier de contenu")
    public Mono<CoursReponse> consulter(@PathVariable UUID coursId, @RequestParam(required = false) Integer version) {
        return cours.consulter(coursId, version)
                .flatMap(d -> contenus.liensDeLecture(d).map(liens -> CoursReponse.de(d, liens)));
    }

    @PutMapping("/{coursId}/descriptif")
    @Operation(summary = "Modifier titre, description, langue, catégorie et niveau de la version en cours d'édition")
    public Mono<CoursReponse> decrire(@PathVariable UUID coursId, @Valid @RequestBody DescriptifRequete r) {
        return cours.decrire(coursId, new DescriptifCommande(r.titre(), r.description(), langue(r.langue()),
                r.categorie(), r.niveau()))
                .map(CoursReponse::de);
    }

    @PutMapping("/{coursId}/diffusion")
    @Operation(summary = "Passer de gratuit à payant (ou l'inverse), avant la première soumission")
    public Mono<CoursReponse> changerDiffusion(@PathVariable UUID coursId, @Valid @RequestBody DiffusionRequete r) {
        return cours.changerDiffusion(coursId, r.diffusion()).map(CoursReponse::de);
    }

    @PostMapping("/{coursId}/soumission")
    @Operation(summary = "Soumettre la dernière version à la revue (elle doit être complète ; cours public : catégorie "
            + "et niveau exigés) ; elle n'est plus modifiable ensuite ; publie catalogue.revue.demandee")
    public Mono<CoursReponse> soumettre(@PathVariable UUID coursId) {
        return cours.soumettre(coursId).map(CoursReponse::de);
    }

    @PostMapping("/{coursId}/versions")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Créer la version suivante d'un cours dont la dernière version est publiée")
    public Mono<CoursReponse> nouvelleVersion(@PathVariable UUID coursId) {
        return cours.creerNouvelleVersion(coursId).map(CoursReponse::de);
    }

    // ------------------------------------------------------------------ sections

    @PostMapping("/{coursId}/sections")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Ajouter une section à la fin du plan")
    public Mono<CoursReponse> ajouterSection(@PathVariable UUID coursId, @Valid @RequestBody TitreRequete r) {
        return cours.ajouterSection(coursId, r.titre()).map(CoursReponse::de);
    }

    @PutMapping("/{coursId}/sections/{sectionId}")
    @Operation(summary = "Renommer une section")
    public Mono<CoursReponse> renommerSection(@PathVariable UUID coursId, @PathVariable UUID sectionId,
            @Valid @RequestBody TitreRequete r) {
        return cours.renommerSection(coursId, sectionId, r.titre()).map(CoursReponse::de);
    }

    @PutMapping("/{coursId}/sections/{sectionId}/position")
    @Operation(summary = "Déplacer une section (position à partir de 1)")
    public Mono<CoursReponse> deplacerSection(@PathVariable UUID coursId, @PathVariable UUID sectionId,
            @Valid @RequestBody PositionRequete r) {
        return cours.deplacerSection(coursId, sectionId, r.position()).map(CoursReponse::de);
    }

    @DeleteMapping("/{coursId}/sections/{sectionId}")
    @Operation(summary = "Supprimer une section et ses unités (version en cours d'édition seulement)")
    public Mono<CoursReponse> supprimerSection(@PathVariable UUID coursId, @PathVariable UUID sectionId) {
        return cours.supprimerSection(coursId, sectionId).map(CoursReponse::de);
    }

    // ------------------------------------------------------------------ unités

    @PostMapping("/{coursId}/sections/{sectionId}/unites")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Ajouter une unité à la fin d'une section (le contenu se dépose ensuite)")
    public Mono<CoursReponse> ajouterUnite(@PathVariable UUID coursId, @PathVariable UUID sectionId,
            @Valid @RequestBody UniteRequete r) {
        return cours.ajouterUnite(coursId, sectionId, r.commande()).map(CoursReponse::de);
    }

    @PutMapping("/{coursId}/unites/{uniteId}")
    @Operation(summary = "Modifier la description d'une unité")
    public Mono<CoursReponse> modifierUnite(@PathVariable UUID coursId, @PathVariable UUID uniteId,
            @Valid @RequestBody UniteRequete r) {
        return cours.modifierUnite(coursId, uniteId, r.commande()).map(CoursReponse::de);
    }

    @PutMapping("/{coursId}/unites/{uniteId}/position")
    @Operation(summary = "Déplacer une unité, dans sa section ou vers une autre")
    public Mono<CoursReponse> deplacerUnite(@PathVariable UUID coursId, @PathVariable UUID uniteId,
            @Valid @RequestBody DeplacementUniteRequete r) {
        return cours.deplacerUnite(coursId, uniteId, r.sectionId(), r.position()).map(CoursReponse::de);
    }

    @DeleteMapping("/{coursId}/unites/{uniteId}")
    @Operation(summary = "Supprimer une unité")
    public Mono<CoursReponse> supprimerUnite(@PathVariable UUID coursId, @PathVariable UUID uniteId) {
        return cours.supprimerUnite(coursId, uniteId).map(CoursReponse::de);
    }

    @PutMapping("/{coursId}/unites/{uniteId}/contenu")
    @Operation(summary = "Déposer le contenu d'une unité : fichierId (vidéo, audio, document), texte (texte, quiz) ou url (lien)")
    public Mono<CoursReponse> definirContenu(@PathVariable UUID coursId, @PathVariable UUID uniteId,
            @Valid @RequestBody ContenuRequete r) {
        return cours.definirContenu(coursId, uniteId, new ContenuCommande(r.fichierId(), r.texte(), r.url()))
                .map(CoursReponse::de);
    }

    @DeleteMapping("/{coursId}/unites/{uniteId}/contenu")
    @Operation(summary = "Retirer le contenu d'une unité")
    public Mono<CoursReponse> retirerContenu(@PathVariable UUID coursId, @PathVariable UUID uniteId) {
        return cours.retirerContenu(coursId, uniteId).map(CoursReponse::de);
    }

    private static String langue(String langue) {
        return langue == null ? "fr" : langue;
    }

    // ------------------------------------------------------------------ requêtes

    public record CreerCoursRequete(
            @NotBlank(message = "Le titre est obligatoire.") @Size(max = VersionCours.TITRE_MAX) String titre,
            @Size(max = VersionCours.DESCRIPTION_MAX) String description,
            @Pattern(regexp = "[a-z]{2}", message = "La langue est un code de deux lettres minuscules (fr, en).") String langue,
            @NotNull(message = "Le mode de diffusion est obligatoire.") ModeDiffusion diffusion,
            @Size(max = VersionCours.CATEGORIE_MAX) String categorie,
            Niveau niveau) {
    }

    public record DescriptifRequete(
            @NotBlank(message = "Le titre est obligatoire.") @Size(max = VersionCours.TITRE_MAX) String titre,
            @Size(max = VersionCours.DESCRIPTION_MAX) String description,
            @Pattern(regexp = "[a-z]{2}", message = "La langue est un code de deux lettres minuscules (fr, en).") String langue,
            @Size(max = VersionCours.CATEGORIE_MAX) String categorie,
            Niveau niveau) {
    }

    public record DiffusionRequete(@NotNull(message = "Le mode de diffusion est obligatoire.") ModeDiffusion diffusion) {
    }

    public record TitreRequete(
            @NotBlank(message = "Le titre est obligatoire.") @Size(max = Section.TITRE_MAX) String titre) {
    }

    public record PositionRequete(@Min(value = 1, message = "La position commence à 1.") int position) {
    }

    public record DeplacementUniteRequete(
            @NotNull(message = "La section de destination est obligatoire.") UUID sectionId,
            @Min(value = 1, message = "La position commence à 1.") int position) {
    }

    /** Par défaut : unité obligatoire, non téléchargeable, hors aperçu. */
    public record UniteRequete(
            @NotBlank(message = "Le titre est obligatoire.") @Size(max = Unite.TITRE_MAX) String titre,
            @NotNull(message = "Le type est obligatoire.") TypeUnite type,
            Boolean obligatoire,
            Boolean telechargeable,
            Boolean apercu,
            @Min(value = 1, message = "Le nombre d'éléments est au moins 1.") Integer nombreElements) {

        UniteCommande commande() {
            return new UniteCommande(titre, type, obligatoire == null || obligatoire,
                    telechargeable != null && telechargeable, apercu != null && apercu, nombreElements);
        }
    }

    /**
     * Exactement une des trois valeurs, selon le type de l'unité ; le service le vérifie.
     * {@code fichierId} : identifiant du fichier rattaché chez M9 ({@code POST /api/plateforme/fichiers}
     * ou {@code /api/plateforme/fichiers/publics}), jamais l'identifiant Kernel.
     */
    public record ContenuRequete(UUID fichierId, String texte, String url) {
    }
}
