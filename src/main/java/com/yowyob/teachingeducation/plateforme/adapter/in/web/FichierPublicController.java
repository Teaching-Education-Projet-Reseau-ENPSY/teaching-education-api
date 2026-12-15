package com.yowyob.teachingeducation.plateforme.adapter.in.web;

import com.yowyob.teachingeducation.plateforme.adapter.in.web.FichierController.FichierReponse;
import com.yowyob.teachingeducation.plateforme.adapter.in.web.FichierController.RattacherFichierRequete;
import com.yowyob.teachingeducation.plateforme.application.port.in.GererFichiersUseCase;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/api/plateforme/fichiers-publics")
@Tag(name = "Plateforme — fichiers publics", description = "Fichiers catalogue, sans institution")
public class FichierPublicController {

    private final GererFichiersUseCase fichiers;

    public FichierPublicController(GererFichiersUseCase fichiers) {
        this.fichiers = fichiers;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Rattacher un fichier public (vendeur connecté)")
    public Mono<FichierReponse> rattacher(@Valid @RequestBody RattacherFichierRequete requete) {
        return fichiers.rattacherPublic(requete.commande()).map(FichierReponse::de);
    }

    @GetMapping
    @Operation(summary = "Lister les fichiers publics du propriétaire connecté")
    public Mono<PageReponse<FichierReponse>> lister(@RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer taille) {
        return fichiers.listerPublics(PageDemandee.de(page, taille)).map(p -> p.map(FichierReponse::de));
    }
}
