package com.yowyob.teachingeducation.plateforme.adapter.in.web;

import com.yowyob.teachingeducation.plateforme.application.port.in.GererFichiersUseCase;
import com.yowyob.teachingeducation.plateforme.domain.Fichier;
import com.yowyob.teachingeducation.plateforme.domain.LienSigne;
import com.yowyob.teachingeducation.plateforme.domain.UsageFichier;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.springframework.http.HttpStatus;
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
@RequestMapping("/api/plateforme/fichiers")
@Tag(name = "Plateforme — fichiers", description = "Façade FILE : métadonnées et liens signés d'une institution")
public class FichierController {

    private final GererFichiersUseCase fichiers;

    public FichierController(GererFichiersUseCase fichiers) {
        this.fichiers = fichiers;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Rattacher un fichier déjà téléversé au Kernel (formateur ou administrateur)")
    public Mono<FichierReponse> rattacher(@Valid @RequestBody RattacherFichierRequete requete) {
        return fichiers.rattacher(requete.commande()).map(FichierReponse::de);
    }

    @GetMapping
    @Operation(summary = "Lister les fichiers de l'institution")
    public Mono<PageReponse<FichierReponse>> lister(@RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer taille) {
        return fichiers.lister(PageDemandee.de(page, taille)).map(p -> p.map(FichierReponse::de));
    }

    @GetMapping("/{fichierId}")
    @Operation(summary = "Consulter les métadonnées d'un fichier")
    public Mono<FichierReponse> consulter(@PathVariable UUID fichierId) {
        return fichiers.consulter(fichierId).map(FichierReponse::de);
    }

    @GetMapping("/{fichierId}/lien")
    @Operation(summary = "Obtenir un lien signé FILE (durée fixée par le Kernel)")
    public Mono<LienSigneReponse> ouvrir(@PathVariable UUID fichierId,
            @RequestParam(required = false) Integer dureeSecondes) {
        Duration duree = dureeSecondes == null ? LienSigne.DUREE_MAX : Duration.ofSeconds(dureeSecondes);
        return fichiers.ouvrir(fichierId, duree).map(LienSigneReponse::de);
    }

    public record RattacherFichierRequete(
            @NotBlank @Size(max = Fichier.KERNEL_ID_MAX) String kernelFileId,
            @NotNull UsageFichier usage,
            @NotBlank @Size(max = Fichier.NOM_MAX) String nom,
            @NotBlank String typeMime,
            @Positive long tailleOctets) {
        GererFichiersUseCase.RattacherFichierCommande commande() {
            return new GererFichiersUseCase.RattacherFichierCommande(kernelFileId, usage, nom, typeMime, tailleOctets);
        }
    }

    public record FichierReponse(UUID id, String kernelFileId, UUID institutionId, String proprietaireId,
            UsageFichier usage, String nom, String typeMime, long tailleOctets, Instant creeLe) {
        static FichierReponse de(Fichier f) {
            return new FichierReponse(f.id(), f.kernelFileId(), f.institutionId(), f.proprietaireId(), f.usage(),
                    f.nom(), f.typeMime(), f.tailleOctets(), f.creeLe());
        }
    }

    public record LienSigneReponse(UUID fichierId, String url, Instant expireLe) {
        static LienSigneReponse de(LienSigne l) {
            return new LienSigneReponse(l.fichierId(), l.url(), l.expireLe());
        }
    }
}
