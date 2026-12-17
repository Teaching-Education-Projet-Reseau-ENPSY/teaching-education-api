package com.yowyob.teachingeducation.evaluation.adapter.in.web;

import com.yowyob.teachingeducation.evaluation.application.port.in.GererDevoirsUseCase;
import com.yowyob.teachingeducation.evaluation.domain.DepotDevoir;
import com.yowyob.teachingeducation.evaluation.domain.Devoir;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;
import org.springframework.http.HttpStatus;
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

@RestController
@RequestMapping("/api/evaluation/devoirs")
@Tag(name = "Évaluation", description = "Devoirs, dépôts et corrections (RF-EVA-01)")
public class DevoirController {

    private final GererDevoirsUseCase devoirs;

    public DevoirController(GererDevoirsUseCase devoirs) {
        this.devoirs = devoirs;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Créer un devoir en brouillon (CU19)")
    public Mono<DevoirReponse> creer(@Valid @RequestBody CreerDevoirRequete requete) {
        return devoirs.creer(new GererDevoirsUseCase.CreerDevoirCommande(
                        requete.matiereId(), requete.titre(), requete.consignes(), requete.dateLimite(),
                        requete.tailleMaxOctets(), requete.typesAutorises()))
                .map(DevoirReponse::de);
    }

    @GetMapping
    @Operation(summary = "Lister les devoirs de l'institution")
    public Mono<PageReponse<DevoirReponse>> lister(
            @RequestParam(required = false) UUID matiereId,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer taille) {
        return devoirs.lister(matiereId, PageDemandee.de(page, taille)).map(p -> p.map(DevoirReponse::de));
    }

    @GetMapping("/{devoirId}")
    @Operation(summary = "Consulter un devoir")
    public Mono<DevoirReponse> consulter(@PathVariable UUID devoirId) {
        return devoirs.consulter(devoirId).map(DevoirReponse::de);
    }

    @PutMapping("/{devoirId}")
    @Operation(summary = "Modifier un devoir (archive la version précédente si déjà publié)")
    public Mono<DevoirReponse> modifier(
            @PathVariable UUID devoirId,
            @Valid @RequestBody ModifierDevoirRequete requete) {
        return devoirs.modifier(devoirId, new GererDevoirsUseCase.ModifierDevoirCommande(
                        requete.titre(), requete.consignes(), requete.dateLimite(),
                        requete.tailleMaxOctets(), requete.typesAutorises()))
                .map(DevoirReponse::de);
    }

    @PostMapping("/{devoirId}/publier")
    @Operation(summary = "Publier un devoir pour les étudiants (CU19)")
    public Mono<DevoirReponse> publier(@PathVariable UUID devoirId) {
        return devoirs.publier(devoirId).map(DevoirReponse::de);
    }

    @PostMapping("/{devoirId}/fermer")
    @Operation(summary = "Fermer un devoir — plus aucun dépôt accepté (CU19)")
    public Mono<DevoirReponse> fermer(@PathVariable UUID devoirId) {
        return devoirs.fermer(devoirId).map(DevoirReponse::de);
    }

    @PostMapping("/{devoirId}/depots")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Déposer un travail pour un devoir (CU20, étudiant)")
    public Mono<DepotDevoirReponse> deposer(
            @PathVariable UUID devoirId,
            @Valid @RequestBody DeposerDevoirRequete requete) {
        return devoirs.deposer(devoirId, new GererDevoirsUseCase.DeposerDevoirCommande(
                        requete.contenuTexte(), requete.fichierId(), requete.nomFichier(),
                        requete.typeFichier(), requete.tailleOctets()))
                .map(DepotDevoirReponse::de);
    }

    @GetMapping("/{devoirId}/depots")
    @Operation(summary = "Lister les dépôts d'un devoir")
    public Mono<PageReponse<DepotDevoirReponse>> listerDepots(
            @PathVariable UUID devoirId,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer taille) {
        return devoirs.listerDepots(devoirId, PageDemandee.de(page, taille)).map(p -> p.map(DepotDevoirReponse::de));
    }

    @PostMapping("/{devoirId}/depots/{depotId}/corriger")
    @Operation(summary = "Corriger un dépôt d'étudiant (CU21)")
    public Mono<DepotDevoirReponse> corrigerDepot(
            @PathVariable UUID devoirId,
            @PathVariable UUID depotId,
            @Valid @RequestBody CorrigerDepotRequete requete) {
        return devoirs.corrigerDepot(devoirId, depotId, requete.commentaire()).map(DepotDevoirReponse::de);
    }

    public record CreerDevoirRequete(
            @NotNull(message = "La matière est obligatoire.") UUID matiereId,
            @NotBlank(message = "Le titre est obligatoire.") @Size(max = Devoir.TITRE_MAX) String titre,
            @NotBlank(message = "Les consignes sont obligatoires.") @Size(max = Devoir.CONSIGNES_MAX) String consignes,
            @NotNull(message = "La date limite est obligatoire.") Instant dateLimite,
            @Min(1) Long tailleMaxOctets,
            @Size(max = 255) String typesAutorises) {
    }

    public record ModifierDevoirRequete(
            @NotBlank(message = "Le titre est obligatoire.") @Size(max = Devoir.TITRE_MAX) String titre,
            @NotBlank(message = "Les consignes sont obligatoires.") @Size(max = Devoir.CONSIGNES_MAX) String consignes,
            @NotNull(message = "La date limite est obligatoire.") Instant dateLimite,
            @Min(1) Long tailleMaxOctets,
            @Size(max = 255) String typesAutorises) {
    }

    public record DevoirReponse(
            UUID id,
            UUID matiereId,
            String titre,
            String consignes,
            Instant dateLimite,
            Long tailleMaxOctets,
            String typesAutorises,
            String statut,
            int version,
            String createurId,
            Instant creeLe,
            Instant publieLe,
            Instant fermeLe) {

        static DevoirReponse de(Devoir d) {
            return new DevoirReponse(d.id(), d.matiereId(), d.titre(), d.consignes(), d.dateLimite(),
                    d.tailleMaxOctets(), d.typesAutorises(), d.statut().name(), d.version(),
                    d.createurId(), d.creeLe(), d.publieLe(), d.fermeLe());
        }
    }

    public record DeposerDevoirRequete(
            @Size(max = 20000) String contenuTexte,
            @Size(max = 120) String fichierId,
            @Size(max = 255) String nomFichier,
            @Size(max = 120) String typeFichier,
            @Min(1) Long tailleOctets) {
    }

    public record CorrigerDepotRequete(
            @NotBlank(message = "Le commentaire de correction est obligatoire.") @Size(max = 4000) String commentaire) {
    }

    public record DepotDevoirReponse(
            UUID id,
            UUID devoirId,
            String etudiantId,
            int numeroTentative,
            boolean estCourant,
            boolean estEnRetard,
            String accuseReception,
            String contenuTexte,
            String fichierId,
            String nomFichier,
            String typeFichier,
            Long tailleOctets,
            Instant deposeLe,
            String commentaireCorrection,
            String corrigePar,
            Instant corrigeLe) {

        static DepotDevoirReponse de(DepotDevoir d) {
            return new DepotDevoirReponse(d.id(), d.devoirId(), d.etudiantId(), d.numeroTentative(),
                    d.estCourant(), d.estEnRetard(), d.accuseReception(), d.contenuTexte(), d.fichierId(),
                    d.nomFichier(), d.typeFichier(), d.tailleOctets(), d.deposeLe(), d.commentaireCorrection(),
                    d.corrigePar(), d.corrigeLe());
        }
    }
}
