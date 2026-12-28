package com.yowyob.teachingeducation.comptes.adapter.archives;

import com.yowyob.teachingeducation.shared.web.Erreurs;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/**
 * Téléchargement par le lien signé que délivre GET /api/comptes/moi/exports/{exportId}/lien. Sans
 * jeton (comme une URL signée du core FILE) : la signature tient lieu d'autorisation. Toute anomalie
 * donne la même réponse 404, sans dire si l'export existe.
 */
@RestController
@Tag(name = "Comptes", description = "Données personnelles des comptes publics (CU02)")
class TelechargementArchiveController {

    static final String NOM_FICHIER = "mes-donnees-teaching-education.zip";

    private final ArchivesExportProvisoires archives;

    TelechargementArchiveController(ArchivesExportProvisoires archives) {
        this.archives = archives;
    }

    @GetMapping(ArchivesExportProvisoires.CHEMIN)
    @Operation(summary = "Archive d'export, par lien signé (provisoire, en attendant la façade fichiers de M9)")
    Mono<ResponseEntity<byte[]>> telecharger(@PathVariable UUID exportId,
            @RequestParam(required = false) Long expire, @RequestParam(required = false) String signature) {
        Mono<byte[]> contenu = expire == null ? Mono.empty() : archives.ouvrir(exportId, expire, signature);
        return contenu
                .map(octets -> ResponseEntity.ok()
                        .contentType(MediaType.parseMediaType("application/zip"))
                        .header(HttpHeaders.CONTENT_DISPOSITION,
                                ContentDisposition.attachment().filename(NOM_FICHIER).build().toString())
                        .cacheControl(CacheControl.noStore())
                        .contentLength(octets.length)
                        .body(octets))
                .switchIfEmpty(Mono.error(new Erreurs.RessourceIntrouvable(
                        "Lien de téléchargement invalide ou expiré : demandez-en un nouveau depuis votre compte.")));
    }
}
