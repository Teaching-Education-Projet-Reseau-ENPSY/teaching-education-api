package com.yowyob.teachingeducation.comptes.adapter.in.web;

import com.yowyob.teachingeducation.comptes.application.port.in.ExporterDonneesUseCase;
import com.yowyob.teachingeducation.comptes.domain.ExportDonnees;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.net.URI;
import java.time.Instant;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/** Contrat docs/contrats/comptes.yaml, export des données (CU02, étapes 3-4). */
@RestController
@RequestMapping("/api/comptes/moi/exports")
@Tag(name = "Comptes", description = "Données personnelles des comptes publics (CU02)")
public class ExportController {

    private final ExporterDonneesUseCase exports;

    public ExportController(ExporterDonneesUseCase exports) {
        this.exports = exports;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(summary = "Demander l'export de mes données (202, archive produite en tâche de fond)")
    public Mono<ExportReponse> demander() {
        return exports.demander().map(ExportReponse::de);
    }

    @GetMapping
    @Operation(summary = "Mes demandes d'export (plus récentes d'abord)")
    public Mono<PageReponse<ExportReponse>> lister(@RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer taille) {
        return exports.lister(PageDemandee.de(page, taille)).map(p -> p.map(ExportReponse::de));
    }

    @GetMapping("/{exportId}")
    @Operation(summary = "Suivre une demande d'export")
    public Mono<ExportReponse> consulter(@PathVariable UUID exportId) {
        return exports.consulter(exportId).map(ExportReponse::de);
    }

    /** Un lien relatif (stockage provisoire) est rendu absolu sur l'adresse par laquelle l'API a été appelée. */
    @GetMapping("/{exportId}/lien")
    @Operation(summary = "Lien de téléchargement de l'archive (signé, 15 minutes au plus)")
    public Mono<LienTelechargementReponse> lien(@PathVariable UUID exportId, ServerHttpRequest requete) {
        return exports.lien(exportId).map(l -> new LienTelechargementReponse(
                l.url().isAbsolute() ? l.url() : requete.getURI().resolve(l.url()), l.expireLe()));
    }

    /** Schéma ExportReponse du contrat. */
    public record ExportReponse(UUID id, String etat, Instant demandeLe, Instant pretLe, Instant disponibleJusquAu,
            Long tailleOctets) {
        static ExportReponse de(ExportDonnees e) {
            return new ExportReponse(e.id(), e.etat().name(), e.demandeLe(), e.pretLe(), e.disponibleJusquAu(),
                    e.tailleOctets());
        }
    }

    /** Schéma LienTelechargementReponse du contrat. */
    public record LienTelechargementReponse(URI url, Instant expireLe) {
    }
}
