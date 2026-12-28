package com.yowyob.teachingeducation.catalogue.adapter.in.web;

import com.yowyob.teachingeducation.catalogue.application.port.in.ReconnaitreCoursUseCase;
import com.yowyob.teachingeducation.catalogue.domain.Reconnaissance;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/**
 * Reconnaissance d'un cours public (CU49, CU50) : dépôt des justificatifs par l'auteur, revue par
 * l'administrateur de la plateforme.
 */
@RestController
@Tag(name = "Catalogue — reconnaissance", description = "Justificatifs et badge « reconnue » d'un cours public")
public class ReconnaissanceController {

    private final ReconnaitreCoursUseCase reconnaissance;

    public ReconnaissanceController(ReconnaitreCoursUseCase reconnaissance) {
        this.reconnaissance = reconnaissance;
    }

    @PostMapping("/api/catalogue/cours/{coursId}/reconnaissance")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Déposer des justificatifs (fichiers M9 hors campus, usage JUSTIFICATIF) pour faire reconnaître "
            + "un cours public")
    public Mono<DemandeReponse> deposer(@PathVariable UUID coursId, @Valid @RequestBody DepotRequete r) {
        return reconnaissance.deposer(coursId, r.justificatifs()).map(DemandeReponse::de);
    }

    @GetMapping("/api/catalogue/cours/{coursId}/reconnaissance")
    @Operation(summary = "Demandes de reconnaissance du cours, les plus récentes d'abord (auteur)")
    public Mono<PageReponse<DemandeReponse>> demandes(@PathVariable UUID coursId,
            @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer taille) {
        return reconnaissance.demandes(coursId, PageDemandee.de(page, taille)).map(p -> p.map(DemandeReponse::de));
    }

    @GetMapping("/api/catalogue/moderation/reconnaissances")
    @Operation(summary = "File des demandes (EN_ATTENTE par défaut), les plus anciennes d'abord (administrateur de la plateforme)")
    public Mono<PageReponse<DemandeReponse>> file(@RequestParam(required = false) Reconnaissance.Etat etat,
            @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer taille) {
        return reconnaissance.file(etat, PageDemandee.de(page, taille)).map(p -> p.map(DemandeReponse::de));
    }

    @GetMapping("/api/catalogue/moderation/reconnaissances/{demandeId}")
    @Operation(summary = "Examiner une demande : justificatifs avec liens de lecture de 15 minutes")
    public Mono<ExamenReponse> examiner(@PathVariable UUID demandeId) {
        return reconnaissance.examiner(demandeId).map(ExamenReponse::de);
    }

    @PostMapping("/api/catalogue/moderation/reconnaissances/{demandeId}/acceptation")
    @Operation(summary = "Accepter : le cours porte le badge « reconnue » ; l'auteur est prévenu")
    public Mono<DemandeReponse> accepter(@PathVariable UUID demandeId) {
        return reconnaissance.accepter(demandeId).map(DemandeReponse::de);
    }

    @PostMapping("/api/catalogue/moderation/reconnaissances/{demandeId}/refus")
    @Operation(summary = "Refuser avec motif ; l'auteur est prévenu")
    public Mono<DemandeReponse> refuser(@PathVariable UUID demandeId,
            @Valid @RequestBody ModerationController.MotifRequete r) {
        return reconnaissance.refuser(demandeId, r.motif()).map(DemandeReponse::de);
    }

    // ------------------------------------------------------------------ requêtes et réponses

    public record DepotRequete(@NotEmpty(message = "Déposez au moins un justificatif.")
            @Size(max = Reconnaissance.JUSTIFICATIFS_MAX) List<UUID> justificatifs) {
    }

    public record DemandeReponse(UUID id, UUID coursId, String auteurId, String etat, String motif, Instant deposeeLe,
            Instant decideeLe, String decideurId, List<UUID> justificatifs) {

        static DemandeReponse de(Reconnaissance r) {
            return new DemandeReponse(r.id(), r.coursId(), r.auteurId(), r.etat().name(), r.motif(), r.deposeeLe(),
                    r.decideeLe(), r.decideurId(), r.justificatifs());
        }
    }

    public record JustificatifReponse(UUID fichierId, String lienLecture) {
    }

    public record ExamenReponse(DemandeReponse demande, String titreCours, List<JustificatifReponse> justificatifs) {

        static ExamenReponse de(ReconnaitreCoursUseCase.Examen e) {
            Map<UUID, String> liens = e.liens();
            return new ExamenReponse(DemandeReponse.de(e.demande()), e.titreCours(), e.demande().justificatifs()
                    .stream().map(f -> new JustificatifReponse(f, liens.get(f))).toList());
        }
    }
}
