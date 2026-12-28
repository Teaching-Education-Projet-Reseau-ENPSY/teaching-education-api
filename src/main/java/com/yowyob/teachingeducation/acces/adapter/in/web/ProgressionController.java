package com.yowyob.teachingeducation.acces.adapter.in.web;

import com.yowyob.teachingeducation.acces.application.port.in.SuivreProgressionUseCase;
import com.yowyob.teachingeducation.acces.application.port.in.SuivreProgressionUseCase.AchatVue;
import com.yowyob.teachingeducation.acces.application.port.in.SuivreProgressionUseCase.ProgressionUniteVue;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** « Mes achats » et progression de l'utilisateur connecté (RF-APP-01, RF-APP-02). */
@RestController
@RequestMapping("/api/acces")
class ProgressionController {

    private final SuivreProgressionUseCase progression;
    private final ContexteRequete contexte;

    ProgressionController(SuivreProgressionUseCase progression, ContexteRequete contexte) {
        this.progression = progression;
        this.contexte = contexte;
    }

    @GetMapping("/achats")
    Flux<AchatVue> mesAchats() {
        return contexte.utilisateur().flatMapMany(moi -> progression.mesAchats(moi.id()));
    }

    @GetMapping("/unites/{uniteId}/progression")
    Mono<ProgressionUniteVue> progression(@PathVariable String uniteId) {
        return contexte.utilisateur().flatMap(moi -> progression.progressionUnite(moi.id(), uniteId));
    }

    @PostMapping("/unites/{uniteId}/progression/elements")
    Mono<ProgressionUniteVue> consommer(@PathVariable String uniteId, @RequestBody ElementsRequete requete) {
        return contexte.utilisateur().flatMap(moi -> progression.consommer(moi.id(), uniteId,
                requete.elements() == null ? List.of() : requete.elements()));
    }

    @PostMapping("/unites/{uniteId}/progression/telechargement")
    Mono<ProgressionUniteVue> telecharger(@PathVariable String uniteId, @RequestBody TelechargementRequete requete) {
        return contexte.utilisateur().flatMap(moi -> progression.telecharger(moi.id(), uniteId, requete.accord()));
    }

    record ElementsRequete(List<Integer> elements) {
    }

    record TelechargementRequete(boolean accord) {
    }
}
