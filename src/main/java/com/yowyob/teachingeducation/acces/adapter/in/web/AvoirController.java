package com.yowyob.teachingeducation.acces.adapter.in.web;

import com.yowyob.teachingeducation.acces.application.port.in.GererAvoirUseCase;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/api/acces")
class AvoirController {

    private final GererAvoirUseCase avoirs;
    private final ContexteRequete contexte;

    AvoirController(GererAvoirUseCase avoirs, ContexteRequete contexte) {
        this.avoirs = avoirs;
        this.contexte = contexte;
    }

    /** Avoir utilisable de l'utilisateur connecté. */
    @GetMapping("/avoir")
    Mono<SoldeReponse> monAvoir() {
        return contexte.utilisateur().flatMap(moi -> avoirs.solde(moi.id())).map(SoldeReponse::new);
    }

    /** Contrôle de conservation réservé à l'administration de la plateforme. */
    @GetMapping("/registre/controle")
    Mono<ControleReponse> controle() {
        return contexte.administrateurPlateforme()
                .then(avoirs.evenementsDesequilibres().collectList())
                .map(liste -> new ControleReponse(liste.isEmpty(), liste));
    }

    record SoldeReponse(long soldeXaf) {
    }

    record ControleReponse(boolean equilibre, List<String> evenementsDesequilibres) {
    }
}
