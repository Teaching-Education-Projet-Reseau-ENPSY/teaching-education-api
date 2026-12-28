package com.yowyob.teachingeducation.catalogue.adapter.in.web;

import com.yowyob.teachingeducation.catalogue.application.port.in.CertifierUseCase;
import com.yowyob.teachingeducation.catalogue.application.port.in.CertifierUseCase.EmissionCommande;
import com.yowyob.teachingeducation.catalogue.application.port.in.CertifierUseCase.FiltreDocuments;
import com.yowyob.teachingeducation.catalogue.application.port.in.CertifierUseCase.RegleCommande;
import com.yowyob.teachingeducation.catalogue.domain.DocumentCertification;
import com.yowyob.teachingeducation.catalogue.domain.EtatDocument;
import com.yowyob.teachingeducation.catalogue.domain.RegleCertification;
import com.yowyob.teachingeducation.catalogue.domain.TypeDocument;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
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
import reactor.core.publisher.Mono;

/**
 * Certification par une institution (CU41 à CU43) : administrateur de l'institution courante,
 * en-tête {@code X-Institution-Id} ; « mes documents » pour tout utilisateur connecté.
 */
@RestController
@RequestMapping("/api/catalogue/certification")
@Tag(name = "Certification", description = "Règles, délivrance et révocation des attestations et certificats")
public class CertificationController {

    private final CertifierUseCase certification;

    public CertificationController(CertifierUseCase certification) {
        this.certification = certification;
    }

    @PutMapping("/cours/{coursId}/regle")
    @Operation(summary = "Définir ou remplacer la règle de certification de la version publiée du cours (CU41)")
    public Mono<RegleReponse> definirRegle(@PathVariable UUID coursId, @Valid @RequestBody RegleRequete r) {
        return certification.definirRegle(coursId, new RegleCommande(Boolean.TRUE.equals(r.attestation()),
                Boolean.TRUE.equals(r.certificat()), r.seuil(), r.programmeVersionId(), r.semestreId(), r.revision()))
                .map(RegleReponse::de);
    }

    @GetMapping("/cours/{coursId}/regle")
    @Operation(summary = "Règle de certification de la version publiée du cours")
    public Mono<RegleReponse> regle(@PathVariable UUID coursId) {
        return certification.regle(coursId).map(RegleReponse::de);
    }

    @GetMapping("/cours/{coursId}/eligibles")
    @Operation(summary = "Apprenants éligibles au document (unités obligatoires terminées ; résultats et seuil pour un certificat)")
    public Mono<List<EligibleReponse>> eligibles(@PathVariable UUID coursId, @RequestParam TypeDocument type) {
        return certification.eligibles(coursId, type).map(e -> new EligibleReponse(e.apprenantId(), e.moyenne()))
                .collectList();
    }

    @PostMapping("/cours/{coursId}/documents")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Délivrer une attestation ou un certificat (CU42) : PDF, code public, empreinte ; "
            + "publie certification.document.emis")
    public Mono<DocumentReponse> emettre(@PathVariable UUID coursId, @Valid @RequestBody EmissionRequete r) {
        return certification.emettre(coursId, new EmissionCommande(r.type(), r.titulaireId(), r.nomTitulaire()))
                .map(DocumentReponse::de);
    }

    @GetMapping("/documents")
    @Operation(summary = "Documents délivrés par l'institution, les plus récents d'abord (filtres état, type, période)")
    public Mono<PageReponse<DocumentReponse>> documents(@RequestParam(required = false) EtatDocument etat,
            @RequestParam(required = false) TypeDocument type, @RequestParam(required = false) Instant du,
            @RequestParam(required = false) Instant au, @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer taille) {
        return certification.documents(new FiltreDocuments(etat, type, du, au), PageDemandee.de(page, taille))
                .map(p -> p.map(DocumentReponse::de));
    }

    @GetMapping("/documents/{documentId}")
    @Operation(summary = "Un document délivré par l'institution")
    public Mono<DocumentReponse> document(@PathVariable UUID documentId) {
        return certification.document(documentId).map(DocumentReponse::de);
    }

    @PostMapping("/documents/{documentId}/revocation")
    @Operation(summary = "Révoquer un document, avec motif (CU43) ; publie certification.document.revoque")
    public Mono<DocumentReponse> revoquer(@PathVariable UUID documentId,
            @Valid @RequestBody ModerationController.MotifRequete r) {
        return certification.revoquer(documentId, r.motif()).map(DocumentReponse::de);
    }

    @GetMapping("/mes-documents")
    @Operation(summary = "Mes attestations et certificats, sans en-tête d'institution")
    public Mono<PageReponse<DocumentReponse>> mesDocuments(@RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer taille) {
        return certification.mesDocuments(PageDemandee.de(page, taille)).map(p -> p.map(DocumentReponse::de));
    }

    // ------------------------------------------------------------------ requêtes et réponses

    /** Certificat : seuil sur 20 et version de programme (M5) exigés. */
    public record RegleRequete(Boolean attestation, Boolean certificat,
            @DecimalMin(value = "0", message = "Le seuil est compris entre 0 et 20.")
            @DecimalMax(value = "20", message = "Le seuil est compris entre 0 et 20.") BigDecimal seuil,
            @Size(max = 64) String programmeVersionId, @Size(max = 64) String semestreId, Long revision) {
    }

    public record EmissionRequete(@NotNull(message = "Le type de document est obligatoire.") TypeDocument type,
            @NotBlank(message = "Le titulaire est obligatoire.") @Size(max = 64) String titulaireId,
            @NotBlank(message = "Le nom du titulaire est obligatoire.")
            @Size(max = DocumentCertification.NOM_MAX) String nomTitulaire) {
    }

    public record RegleReponse(UUID id, UUID coursId, UUID institutionId, int version, boolean attestation,
            boolean certificat, BigDecimal seuil, String programmeVersionId, String semestreId, String definiPar,
            Instant definiLe, long revision) {

        static RegleReponse de(RegleCertification r) {
            return new RegleReponse(r.id(), r.coursId(), r.institutionId(), r.numero(), r.attestation(),
                    r.certificat(), r.seuil(), r.programmeVersionId(), r.semestreId(), r.definiPar(), r.definiLe(),
                    r.revision());
        }
    }

    public record EligibleReponse(String apprenantId, BigDecimal moyenne) {
    }

    /** Vue de l'institution émettrice et du titulaire. */
    public record DocumentReponse(UUID id, String code, String type, String etat, UUID coursId, int version,
            String formationTitre, UUID institutionId, String titulaireId, String titulaireNom, BigDecimal moyenne,
            BigDecimal seuil, String etatEmetteurALEmission, Instant emisLe, String emisPar, Instant revoqueLe,
            String revoquePar, String motifRevocation, String empreinte, String verification) {

        static DocumentReponse de(DocumentCertification d) {
            return new DocumentReponse(d.id(), d.code(), d.type().name(), d.etat().name(), d.coursId(), d.numero(),
                    d.formationTitre(), d.institutionId(), d.titulaireId(), d.titulaireNom(), d.moyenne(), d.seuil(),
                    d.etatEmetteur().name(), d.emisLe(), d.emisPar(), d.revoqueLe(), d.revoquePar(),
                    d.motifRevocation(), d.empreinte(),
                    com.yowyob.teachingeducation.catalogue.domain.DocumentPdf.CHEMIN_VERIFICATION + d.code());
        }
    }
}
