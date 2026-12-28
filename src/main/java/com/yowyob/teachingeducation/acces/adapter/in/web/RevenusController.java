package com.yowyob.teachingeducation.acces.adapter.in.web;

import com.yowyob.teachingeducation.acces.application.port.in.RegistreRevenusUseCase;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import java.time.Instant;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/** Relevés du registre des revenus (K39). Lecture seule : le registre ne fait aucun versement. */
@RestController
@RequestMapping("/api/acces/revenus")
class RevenusController {

    private final RegistreRevenusUseCase registre;
    private final ContexteRequete contexte;

    RevenusController(RegistreRevenusUseCase registre, ContexteRequete contexte) {
        this.registre = registre;
        this.contexte = contexte;
    }

    /**
     * Chiffre d'affaires d'un vendeur. Lisible par l'administrateur de la plateforme, ou par le vendeur lui-même
     * (son identifiant, ou l'organisation Kernel de sa session).
     */
    @GetMapping("/vendeurs/{vendeurId}")
    Mono<ReleveVendeur> vendeur(@PathVariable String vendeurId, @RequestParam(required = false) Instant du,
            @RequestParam(required = false) Instant au) {
        return contexte.utilisateur()
                .flatMap(moi -> {
                    boolean soi = vendeurId.equals(moi.id()) || vendeurId.equals(moi.organisationKernel());
                    return soi ? Mono.just(moi) : contexte.administrateurPlateforme();
                })
                .then(registre.chiffreAffaires(vendeurId, du, au))
                .map(ca -> new ReleveVendeur(vendeurId, ca, du, au));
    }

    /** Commissions de la plateforme (administrateur de la plateforme). */
    @GetMapping("/plateforme")
    Mono<ReleveCommissions> plateforme(@RequestParam(required = false) Instant du,
            @RequestParam(required = false) Instant au) {
        return contexte.administrateurPlateforme()
                .then(registre.commissions(du, au))
                .map(c -> new ReleveCommissions(c, du, au));
    }

    record ReleveVendeur(String vendeurId, long chiffreAffairesXaf, Instant du, Instant au) {
    }

    record ReleveCommissions(long commissionsXaf, Instant du, Instant au) {
    }
}
