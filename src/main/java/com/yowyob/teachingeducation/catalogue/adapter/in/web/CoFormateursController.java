package com.yowyob.teachingeducation.catalogue.adapter.in.web;

import com.yowyob.teachingeducation.catalogue.application.port.in.AttribuerCoursUseCase;
import com.yowyob.teachingeducation.catalogue.application.port.in.AttribuerCoursUseCase.Permissions;
import com.yowyob.teachingeducation.catalogue.domain.Attribution;
import com.yowyob.teachingeducation.catalogue.domain.VersionCours;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/**
 * Co-formateurs d'un cours (CU38). Cours de campus : en-tête {@code X-Institution-Id}. Le co-formateur
 * édite et versionne ; seul l'auteur (ou un administrateur du campus) décide diffusion et soumission.
 */
@RestController
@Tag(name = "Catalogue — co-formateurs")
public class CoFormateursController {

    private final AttribuerCoursUseCase attributions;

    public CoFormateursController(AttribuerCoursUseCase attributions) {
        this.attributions = attributions;
    }

    @PostMapping("/api/catalogue/cours/{coursId}/co-formateurs")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Attribuer le cours à un co-formateur (auteur, ou administrateur du campus) ; "
            + "publie catalogue.co_formateur.attribue")
    public Mono<AttributionReponse> attribuer(@PathVariable UUID coursId, @Valid @RequestBody AttributionRequete r) {
        return attributions.attribuer(coursId, r.utilisateurId()).map(AttributionReponse::de);
    }

    @GetMapping("/api/catalogue/cours/{coursId}/co-formateurs")
    @Operation(summary = "Co-formateurs actifs du cours")
    public Mono<List<AttributionReponse>> coFormateurs(@PathVariable UUID coursId) {
        return attributions.coFormateurs(coursId).map(AttributionReponse::de).collectList();
    }

    @PostMapping("/api/catalogue/cours/{coursId}/co-formateurs/{utilisateurId}/retrait")
    @Operation(summary = "Retirer l'attribution (TE-15-11) ; publie catalogue.co_formateur.retire")
    public Mono<AttributionReponse> retirer(@PathVariable UUID coursId, @PathVariable String utilisateurId,
            @Valid @RequestBody(required = false) RetraitRequete r) {
        return attributions.retirer(coursId, utilisateurId, r == null ? null : r.motif()).map(AttributionReponse::de);
    }

    @GetMapping("/api/catalogue/cours/{coursId}/permissions")
    @Operation(summary = "Rôle et actions permises à l'utilisateur connecté sur le cours (TE-08-52)")
    public Mono<Permissions> permissions(@PathVariable UUID coursId) {
        return attributions.permissions(coursId);
    }

    @GetMapping("/api/catalogue/co-formateur/cours")
    @Operation(summary = "Cours qui me sont attribués comme co-formateur")
    public Mono<List<AttributionReponse>> mesAttributions() {
        return attributions.mesAttributions().map(AttributionReponse::de).collectList();
    }

    public record AttributionRequete(
            @NotBlank(message = "L'utilisateur est obligatoire.") @Size(max = Attribution.IDENTIFIANT_MAX) String utilisateurId) {
    }

    public record RetraitRequete(@Size(max = VersionCours.MOTIF_MAX) String motif) {
    }

    public record AttributionReponse(UUID id, UUID coursId, UUID institutionId, String coFormateurId,
            String attribueePar, Instant attribueeLe, Instant retireeLe, String retireePar, String motifRetrait) {

        static AttributionReponse de(Attribution a) {
            return new AttributionReponse(a.id(), a.coursId(), a.institutionId(), a.coFormateurId(), a.attribueePar(),
                    a.attribueeLe(), a.retireeLe(), a.retireePar(), a.motifRetrait());
        }
    }
}
