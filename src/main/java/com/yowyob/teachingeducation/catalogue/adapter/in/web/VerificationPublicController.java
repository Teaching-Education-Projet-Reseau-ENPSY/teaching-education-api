package com.yowyob.teachingeducation.catalogue.adapter.in.web;

import com.yowyob.teachingeducation.catalogue.application.port.in.VerifierDocumentUseCase;
import com.yowyob.teachingeducation.catalogue.application.port.in.VerifierDocumentUseCase.Verification;
import com.yowyob.teachingeducation.catalogue.domain.CodeDocument;
import com.yowyob.teachingeducation.catalogue.domain.DocumentCertification;
import com.yowyob.teachingeducation.catalogue.domain.Emetteur;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/**
 * Vérification publique des attestations et certificats, SANS jeton (CU40, RF-CRT-02). Un document
 * révoqué ne montre que son type, son état, sa date de révocation et son émetteur (TE-14-53).
 */
@RestController
@RequestMapping("/api/public/certificats")
@Tag(name = "Certification — vérification publique", description = "Vérifier un document par son code, sans compte")
public class VerificationPublicController {

    private final VerifierDocumentUseCase verification;

    public VerificationPublicController(VerifierDocumentUseCase verification) {
        this.verification = verification;
    }

    @GetMapping("/{code}")
    @Operation(summary = "Vérifier un document par son code (tirets et espaces ignorés) ; 404 si le code est inconnu")
    public Mono<VerificationReponse> verifier(@PathVariable String code) {
        return verification.verifier(code).map(VerificationReponse::de);
    }

    @GetMapping("/{code}/pdf")
    @Operation(summary = "PDF d'un document valide ; 404 s'il est révoqué ou inconnu")
    public Mono<ResponseEntity<byte[]>> pdf(@PathVariable String code) {
        return verification.pdf(code).map(octets -> ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline()
                        .filename("document-" + CodeDocument.normaliser(code) + ".pdf").build().toString())
                .body(octets));
    }

    @PostMapping("/{code}/empreinte")
    @Operation(summary = "Comparer l'empreinte SHA-256 d'un PDF à celle enregistrée (TE-14-13)")
    public Mono<ConcordanceReponse> comparer(@PathVariable String code, @Valid @RequestBody EmpreinteRequete r) {
        return verification.comparerEmpreinte(code, r.empreinte()).map(ConcordanceReponse::new);
    }

    @GetMapping("/emetteurs/{institutionId}")
    @Operation(summary = "État actuel d'une institution émettrice (VERIFIEE, SUSPENDUE, REVOQUEE ou INCONNUE)")
    public Mono<EmetteurReponse> emetteur(@PathVariable UUID institutionId) {
        return verification.emetteur(institutionId).map(EmetteurReponse::de);
    }

    // ------------------------------------------------------------------ requêtes et réponses

    public record EmpreinteRequete(@NotBlank(message = "L'empreinte est obligatoire.") String empreinte) {
    }

    public record ConcordanceReponse(boolean concorde) {
    }

    public record EmetteurReponse(UUID institutionId, String etat, Instant depuis) {

        static EmetteurReponse de(Emetteur e) {
            return new EmetteurReponse(e.institutionId(), e.etat().name(), e.depuis());
        }
    }

    /**
     * Document VALIDE : tout ce qui figure sur le PDF, l'état de l'émetteur (actuel et à l'émission)
     * et le contrôle d'intégrité. Document RÉVOQUÉ : type, état, date de révocation et émetteur.
     * {@code origineNom} : le nom est déclaré par l'institution qui délivre, la plateforme ne contrôle
     * que le compte du titulaire.
     */
    public record VerificationReponse(String code, String type, String etat, Instant revoqueLe, String titulaireNom,
            String formationTitre, UUID coursId, Integer version, BigDecimal moyenne, BigDecimal seuil, Instant emisLe,
            UUID institutionId, String etatEmetteur, String etatEmetteurALEmission, String integrite,
            String empreinte, String origineNom) {

        static final String NOM_DECLARE = "DECLARE_PAR_L_INSTITUTION";

        static VerificationReponse de(Verification v) {
            DocumentCertification d = v.document();
            String code = CodeDocument.lisible(d.code());
            if (!d.estValide()) {
                return new VerificationReponse(code, d.type().name(), d.etat().name(), d.revoqueLe(), null, null, null,
                        null, null, null, null, d.institutionId(), v.emetteurActuel().etat().name(), null, null, null, null);
            }
            return new VerificationReponse(code, d.type().name(), d.etat().name(), null, d.titulaireNom(),
                    d.formationTitre(), d.coursId(), d.numero(), d.moyenne(), d.seuil(), d.emisLe(), d.institutionId(),
                    v.emetteurActuel().etat().name(), d.etatEmetteur().name(), v.integre() ? "INTACTE" : "ALTEREE",
                    d.empreinte(), NOM_DECLARE);
        }
    }
}
