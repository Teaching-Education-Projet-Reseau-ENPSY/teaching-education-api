package com.yowyob.teachingeducation.institutions.adapter.in.web;

import com.yowyob.teachingeducation.institutions.application.port.in.GererVerificationInstitutionUseCase;
import com.yowyob.teachingeducation.institutions.application.port.in.ConsultationInstitution;
import com.yowyob.teachingeducation.institutions.application.port.in.InscrireInstitutionUseCase;
import com.yowyob.teachingeducation.institutions.domain.DecisionVerification;
import com.yowyob.teachingeducation.institutions.domain.EtatInstitution;
import com.yowyob.teachingeducation.institutions.domain.Institution;
import com.yowyob.teachingeducation.institutions.domain.TransitionInstitution;
import com.yowyob.teachingeducation.institutions.domain.TypeInstitution;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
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
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * API REST du module institutions (CU03, CU04, CU05), alignée sur {@code docs/contrats/institutions.yaml}.
 */
@RestController
@RequestMapping("/api/institutions")
@Tag(name = "Institutions", description = "Inscription, file de vérification et cycle de vie des institutions (M3)")
public class InstitutionController {

    private final InscrireInstitutionUseCase inscription;
    private final GererVerificationInstitutionUseCase verification;

    public InstitutionController(
            InscrireInstitutionUseCase inscription,
            GererVerificationInstitutionUseCase verification) {
        this.inscription = inscription;
        this.verification = verification;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Inscrire une institution (CU03)")
    public Mono<InstitutionReponse> inscrire(@Valid @RequestBody InscrireInstitutionRequete requete) {
        boolean soumettre = requete.soumettre() == null || requete.soumettre();
        return inscription.inscrire(new InscrireInstitutionUseCase.InscrireInstitutionCommande(
                requete.nom(),
                requete.pays(),
                requete.code(),
                requete.type(),
                requete.representantLegal(),
                requete.emailInstitutionnel(),
                requete.pieceIdentiteRepresentantRef(),
                requete.piecesReferences(),
                soumettre))
                .map(InstitutionReponse::de);
    }

    @GetMapping
    @Operation(summary = "Lister les institutions (administrateur de la plateforme)")
    public Mono<PageReponse<InstitutionReponse>> lister(
            @RequestParam(required = false) EtatInstitution etat,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer taille) {
        return verification.lister(etat, PageDemandee.de(page, taille)).map(p -> p.map(InstitutionReponse::de));
    }

    @GetMapping("/a-verifier")
    @Operation(summary = "Consulter la file de vérification des dossiers en attente (CU04)")
    public Mono<PageReponse<InstitutionReponse>> fileVerification(
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer taille) {
        return verification.fileVerification(PageDemandee.de(page, taille)).map(p -> p.map(InstitutionReponse::de));
    }

    @GetMapping("/{institutionId}")
    @Operation(summary = "Consulter le dossier et l'état d'une institution")
    public Mono<InstitutionConsultationReponse> consulter(@PathVariable UUID institutionId) {
        return inscription.consulter(institutionId).map(consultation -> {
            if (consultation instanceof ConsultationInstitution.Dossier dossier) {
                return (InstitutionConsultationReponse) InstitutionReponse.de(dossier.institution());
            }
            ConsultationInstitution.Resume resume = (ConsultationInstitution.Resume) consultation;
            return new InstitutionResumeReponse(
                    resume.nom(), resume.code(), resume.badgeVerifie(), resume.organisationKernelId());
        });
    }

    @PutMapping("/{institutionId}/dossier")
    @Operation(summary = "Compléter ou soumettre le dossier de vérification d'une institution (CU03)")
    public Mono<InstitutionReponse> completerDossier(
            @PathVariable UUID institutionId,
            @Valid @RequestBody CompleterDossierRequete requete) {
        boolean soumettre = requete.soumettre() == null || requete.soumettre();
        return inscription.completerDossier(new InscrireInstitutionUseCase.CompleterDossierCommande(
                institutionId,
                requete.pieceIdentiteRepresentantRef(),
                requete.piecesReferences(),
                soumettre))
                .map(InstitutionReponse::de);
    }

    @PostMapping("/{institutionId}/verifier")
    @Operation(summary = "Accepter ou refuser une institution en attente (CU04)")
    public Mono<InstitutionReponse> verifier(
            @PathVariable UUID institutionId,
            @Valid @RequestBody VerifierInstitutionRequete requete) {
        return verification.verifier(institutionId, requete.decision(), requete.motif())
                .map(InstitutionReponse::de);
    }

    @PostMapping("/{institutionId}/suspendre")
    @Operation(summary = "Suspendre une institution vérifiée avec motif (CU05)")
    public Mono<InstitutionReponse> suspendre(
            @PathVariable UUID institutionId,
            @Valid @RequestBody MotifRequete requete) {
        return verification.suspendre(institutionId, requete.motif()).map(InstitutionReponse::de);
    }

    @PostMapping("/{institutionId}/retablir")
    @Operation(summary = "Rétablir une institution suspendue (CU05)")
    public Mono<InstitutionReponse> retablir(@PathVariable UUID institutionId) {
        return verification.retablir(institutionId).map(InstitutionReponse::de);
    }

    @PostMapping("/{institutionId}/revoquer")
    @Operation(summary = "Demander la révocation définitive d'une institution (CU05, étape 1/2)")
    public Mono<InstitutionReponse> demanderRevocation(
            @PathVariable UUID institutionId,
            @Valid @RequestBody MotifRequete requete) {
        return verification.demanderRevocation(institutionId, requete.motif()).map(InstitutionReponse::de);
    }

    @PostMapping("/{institutionId}/revoquer/confirmer")
    @Operation(summary = "Confirmer ou rejeter la révocation par un second administrateur (CU05, étape 2/2)")
    public Mono<InstitutionReponse> confirmerRevocation(
            @PathVariable UUID institutionId,
            @Valid @RequestBody ConfirmerRevocationRequete requete) {
        return verification.confirmerRevocation(institutionId, requete.confirme()).map(InstitutionReponse::de);
    }

    @GetMapping("/{institutionId}/historique")
    @Operation(summary = "Consulter le journal des décisions et transitions d'état d'une institution")
    public Flux<TransitionInstitutionReponse> historique(@PathVariable UUID institutionId) {
        return verification.historique(institutionId).map(TransitionInstitutionReponse::de);
    }

    public record InscrireInstitutionRequete(
            @NotBlank(message = "Le nom est obligatoire.") @Size(max = Institution.NOM_MAX) String nom,
            @NotBlank(message = "Le pays est obligatoire.") @Size(max = Institution.PAYS_MAX) String pays,
            @NotBlank(message = "Le code est obligatoire.") @Size(max = Institution.CODE_MAX) String code,
            @NotNull(message = "Le type d'institution est obligatoire.") TypeInstitution type,
            @NotBlank(message = "Le représentant légal est obligatoire.") @Size(max = Institution.REPRESENTANT_MAX) String representantLegal,
            @NotBlank(message = "L'e-mail institutionnel est obligatoire.") @Email(message = "L'e-mail institutionnel est invalide.") @Size(max = Institution.EMAIL_MAX) String emailInstitutionnel,
            @Size(max = 128) String pieceIdentiteRepresentantRef,
            List<@Size(max = 128) String> piecesReferences,
            Boolean soumettre) {
    }

    public record CompleterDossierRequete(
            @Size(max = 128) String pieceIdentiteRepresentantRef,
            List<@Size(max = 128) String> piecesReferences,
            Boolean soumettre) {
    }

    public record VerifierInstitutionRequete(
            @NotNull(message = "La décision est obligatoire.") DecisionVerification decision,
            @Size(max = Institution.MOTIF_MAX) String motif) {
    }

    public record MotifRequete(
            @NotBlank(message = "Le motif est obligatoire.") @Size(max = Institution.MOTIF_MAX) String motif) {
    }

    public record ConfirmerRevocationRequete(
            @NotNull(message = "La confirmation est obligatoire.") Boolean confirme) {
    }

    public record InstitutionReponse(
            UUID id,
            String nom,
            String pays,
            String code,
            TypeInstitution type,
            String representantLegal,
            String emailInstitutionnel,
            EtatInstitution etat,
            boolean dossierComplet,
            String pieceIdentiteRepresentantRef,
            List<String> piecesReferences,
            boolean kycVerifie,
            boolean badgeVerifie,
            String organisationKernelId,
            String motifDecision,
            String revocationDemandeePar,
            String revocationMotif,
            Instant creeLe,
            Instant soumisLe,
            Instant verifieeLe,
            Instant modifieeLe) implements InstitutionConsultationReponse {

        static InstitutionReponse de(Institution i) {
            return new InstitutionReponse(
                    i.id(),
                    i.nom(),
                    i.pays(),
                    i.code(),
                    i.type(),
                    i.representantLegal(),
                    i.emailInstitutionnel(),
                    i.etat(),
                    i.dossierComplet(),
                    i.pieceIdentiteRepresentantRef(),
                    i.piecesReferences(),
                    i.kycVerifie(),
                    i.badgeVerifie(),
                    i.organisationKernelId(),
                    i.motifDecision(),
                    i.revocationDemandeePar(),
                    i.revocationMotif(),
                    i.creeLe(),
                    i.soumisLe(),
                    i.verifieeLe(),
                    i.modifieeLe());
        }
    }

    @Schema(oneOf = {InstitutionReponse.class, InstitutionResumeReponse.class})
    public sealed interface InstitutionConsultationReponse
            permits InstitutionReponse, InstitutionResumeReponse {
    }

    public record InstitutionResumeReponse(
            String nom, String code, boolean badgeVerifie, String organisationKernelId)
            implements InstitutionConsultationReponse {
    }

    public record TransitionInstitutionReponse(
            UUID id,
            UUID institutionId,
            EtatInstitution etatPrecedent,
            EtatInstitution nouvelEtat,
            String action,
            String motif,
            String auteurId,
            Instant creeLe) {

        static TransitionInstitutionReponse de(TransitionInstitution t) {
            return new TransitionInstitutionReponse(
                    t.id(),
                    t.institutionId(),
                    t.etatPrecedent(),
                    t.nouvelEtat(),
                    t.action(),
                    t.motif(),
                    t.auteurId(),
                    t.creeLe());
        }
    }
}
