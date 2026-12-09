package com.yowyob.teachingeducation.evaluation.adapter.in.web;

import com.yowyob.teachingeducation.evaluation.application.port.in.GererResultatsBulletinsUseCase;
import com.yowyob.teachingeducation.evaluation.domain.Bulletin;
import com.yowyob.teachingeducation.evaluation.domain.CalculateurMoyennes;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/api/evaluation")
@Tag(name = "Évaluation", description = "Moyennes, crédits, espace Mes notes et bulletins PDF (CU23, CU24, CU25)")
public class ResultatBulletinController {

    private final GererResultatsBulletinsUseCase service;

    public ResultatBulletinController(GererResultatsBulletinsUseCase service) {
        this.service = service;
    }

    @GetMapping("/resultats/moi")
    @Operation(summary = "Consulter ses notes publiées, moyennes et crédits (CU24)")
    public Mono<ResultatSemestreReponse> mesResultats(
            @RequestParam UUID programmeVersionId,
            @RequestParam UUID semestreId) {
        return service.consulterMesResultats(programmeVersionId, semestreId).map(ResultatSemestreReponse::de);
    }

    @GetMapping("/resultats/etudiants/{etudiantId}")
    @Operation(summary = "Consulter les résultats publiés d'un étudiant")
    public Mono<ResultatSemestreReponse> resultatsEtudiant(
            @PathVariable String etudiantId,
            @RequestParam UUID programmeVersionId,
            @RequestParam UUID semestreId) {
        return service.consulterResultatsEtudiant(etudiantId, programmeVersionId, semestreId)
                .map(ResultatSemestreReponse::de);
    }

    @PostMapping("/resultats/recalculer")
    @Operation(summary = "Calculer ou rejouer le calcul des moyennes et crédits (CU23)")
    public Mono<ResultatSemestreReponse> recalculer(@Valid @RequestBody RecalculerResultatRequete requete) {
        return service.recalculer(requete.etudiantId(), requete.programmeVersionId(), requete.semestreId())
                .map(ResultatSemestreReponse::de);
    }

    @PostMapping("/bulletins")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Générer ou mettre à jour le bulletin PDF d'un semestre clôturé (CU25)")
    public Mono<BulletinReponse> genererBulletin(@Valid @RequestBody GenererBulletinRequete requete) {
        return service.genererBulletin(new GererResultatsBulletinsUseCase.GenererBulletinCommande(
                        requete.etudiantId(), requete.programmeVersionId(), requete.semestreId()))
                .map(BulletinReponse::de);
    }

    @GetMapping("/bulletins")
    @Operation(summary = "Lister les bulletins générés")
    public Mono<PageReponse<BulletinReponse>> listerBulletins(
            @RequestParam(required = false) String etudiantId,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer taille) {
        return service.listerBulletins(etudiantId, PageDemandee.de(page, taille)).map(p -> p.map(BulletinReponse::de));
    }

    @GetMapping("/bulletins/{bulletinId}/pdf")
    @Operation(summary = "Télécharger le fichier PDF d'un bulletin (CU25)")
    public Mono<ResponseEntity<byte[]>> telechargerPdf(@PathVariable UUID bulletinId) {
        return service.telechargerBulletinPdf(bulletinId)
                .map(bulletin -> {
                    HttpHeaders headers = new HttpHeaders();
                    headers.setContentType(MediaType.APPLICATION_PDF);
                    headers.setContentDisposition(ContentDisposition.attachment()
                            .filename("bulletin-" + bulletin.etudiantId() + "-v" + bulletin.version() + ".pdf")
                            .build());
                    return ResponseEntity.ok().headers(headers).body(bulletin.contenuPdf());
                });
    }

    public record RecalculerResultatRequete(
            @NotBlank @Size(max = 64) String etudiantId,
            @NotNull UUID programmeVersionId,
            @NotNull UUID semestreId) {
    }

    public record GenererBulletinRequete(
            @Size(max = 64) String etudiantId,
            @NotNull UUID programmeVersionId,
            @NotNull UUID semestreId) {
    }

    public record BulletinReponse(
            UUID id,
            String etudiantId,
            UUID programmeVersionId,
            UUID semestreId,
            int version,
            String statut,
            UUID remplaceParId,
            UUID calculId,
            String fichierId,
            String empreinteSha256,
            String generePar,
            Instant genereLe) {

        static BulletinReponse de(Bulletin b) {
            return new BulletinReponse(b.id(), b.etudiantId(), b.programmeVersionId(), b.semestreId(),
                    b.version(), b.statut().name(), b.remplaceParId(), b.calculId(), b.fichierId(),
                    b.empreinteSha256(), b.generePar(), b.genereLe());
        }
    }

    public record ResultatSemestreReponse(
            UUID calculId,
            String etudiantId,
            UUID programmeVersionId,
            UUID semestreId,
            int reglementVersion,
            BigDecimal seuilValidation,
            BigDecimal moyenneSemestre,
            boolean nonEvalue,
            int creditsAcquis,
            int creditsTotaux,
            Instant calculeLe,
            List<UeResultatReponse> ues) {

        static ResultatSemestreReponse de(CalculateurMoyennes.ResultatSemestre r) {
            return new ResultatSemestreReponse(r.calculId(), r.etudiantId(), r.programmeVersionId(),
                    r.semestreId(), r.reglementVersion(), r.seuilValidation(), r.moyenneSemestre(),
                    r.nonEvalue(), r.creditsAcquis(), r.creditsTotaux(), r.calculeLe(),
                    r.ues().stream().map(UeResultatReponse::de).toList());
        }
    }

    public record UeResultatReponse(
            UUID ueId,
            String code,
            String libelle,
            int credits,
            int creditsAcquis,
            BigDecimal moyenne,
            boolean nonEvaluee,
            boolean validee,
            List<MatiereResultatReponse> matieres) {

        static UeResultatReponse de(CalculateurMoyennes.ResultatUe u) {
            return new UeResultatReponse(u.ueId(), u.code(), u.libelle(), u.credits(), u.creditsAcquis(),
                    u.moyenne(), u.nonEvaluee(), u.validee(),
                    u.matieres().stream().map(MatiereResultatReponse::de).toList());
        }
    }

    public record MatiereResultatReponse(
            UUID matiereId,
            String code,
            String libelle,
            BigDecimal coefficient,
            BigDecimal moyenne,
            boolean nonEvaluee,
            List<DetailNoteReponse> notes) {

        static MatiereResultatReponse de(CalculateurMoyennes.ResultatMatiere m) {
            return new MatiereResultatReponse(m.matiereId(), m.code(), m.libelle(), m.coefficient(),
                    m.moyenne(), m.nonEvaluee(),
                    m.notes().stream().map(DetailNoteReponse::de).toList());
        }
    }

    public record DetailNoteReponse(
            UUID evaluationId,
            String titre,
            String type,
            BigDecimal coefficient,
            BigDecimal noteRetenueSur20,
            String statutPresence,
            boolean exclue,
            int versionNote) {

        static DetailNoteReponse de(CalculateurMoyennes.DetailNoteEvaluation d) {
            return new DetailNoteReponse(d.evaluationId(), d.titre(), d.type().name(), d.coefficient(),
                    d.noteRetenueSur20(), d.statutPresence().name(), d.exclue(), d.versionNote());
        }
    }
}
