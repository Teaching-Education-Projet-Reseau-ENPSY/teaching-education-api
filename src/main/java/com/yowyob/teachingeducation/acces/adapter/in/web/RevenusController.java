package com.yowyob.teachingeducation.acces.adapter.in.web;

import com.yowyob.teachingeducation.acces.application.port.in.AutoriserReleveVendeurUseCase;
import com.yowyob.teachingeducation.acces.application.port.in.RegistreRevenusUseCase;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import com.yowyob.teachingeducation.shared.web.Erreurs;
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
    private final AutoriserReleveVendeurUseCase acces;
    private final ContexteRequete contexte;

    RevenusController(RegistreRevenusUseCase registre, AutoriserReleveVendeurUseCase acces,
            ContexteRequete contexte) {
        this.registre = registre;
        this.acces = acces;
        this.contexte = contexte;
    }

    /**
     * Chiffre d'affaires d'un vendeur (une organisation Yowyob). Lisible par l'administrateur de la plateforme,
     * par l'administrateur de l'institution propriétaire de l'organisation, ou par le formateur pour son
     * organisation personnelle. Un membre ou un étudiant de l'institution reçoit 403.
     */
    @GetMapping("/vendeurs/{vendeurId}")
    Mono<ReleveVendeur> vendeur(@PathVariable String vendeurId, @RequestParam(required = false) Instant du,
            @RequestParam(required = false) Instant au) {
        return contexte.utilisateur()
                .flatMap(moi -> estAdministrateurPlateforme()
                        .flatMap(admin -> acces.exiger(moi.id(), moi.organisationKernel(), admin, vendeurId)))
                .then(registre.chiffreAffaires(vendeurId, du, au))
                .map(ca -> new ReleveVendeur(vendeurId, ca, du, au));
    }

    private Mono<Boolean> estAdministrateurPlateforme() {
        return contexte.administrateurPlateforme()
                .thenReturn(true)
                .onErrorResume(Erreurs.AccesRefuse.class, e -> Mono.just(false));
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
