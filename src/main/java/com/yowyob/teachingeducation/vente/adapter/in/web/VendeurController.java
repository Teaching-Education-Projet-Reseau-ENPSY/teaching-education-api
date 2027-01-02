package com.yowyob.teachingeducation.vente.adapter.in.web;

import com.yowyob.teachingeducation.vente.application.port.in.GererVendeurUseCase;
import com.yowyob.teachingeducation.vente.domain.CompteVendeur;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/**
 * Organisation retenue pour encaisser les ventes du formateur indépendant connecté (lecture seule :
 * elle vient de sa session, à son premier prix ; jamais désignée librement).
 */
@RestController
@RequestMapping("/api/vente/vendeur")
@Tag(name = "Vente - vendeur", description = "Organisation qui reçoit la part du formateur indépendant")
public class VendeurController {

    private final GererVendeurUseCase vendeurs;

    public VendeurController(GererVendeurUseCase vendeurs) {
        this.vendeurs = vendeurs;
    }

    @GetMapping
    @Operation(summary = "Mon organisation d'encaissement (formateur indépendant)")
    public Mono<CompteVendeurReponse> monCompte() {
        return vendeurs.monCompte().map(CompteVendeurReponse::de);
    }

    public record CompteVendeurReponse(String organisationId, String portefeuilleId, Instant verifieLe) {

        static CompteVendeurReponse de(CompteVendeur c) {
            return new CompteVendeurReponse(c.organisationId(), c.portefeuilleId(), c.verifieLe());
        }
    }
}
