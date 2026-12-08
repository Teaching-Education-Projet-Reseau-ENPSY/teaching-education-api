package com.yowyob.teachingeducation.shared.autorisation.adapter.in.web;

import com.yowyob.teachingeducation.shared.autorisation.application.port.in.GererAutorisationsUseCase;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.autorisation.domain.RolePlateforme;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/**
 * Qui suis-je ? Appelé par le frontend juste après la connexion, pour savoir quoi afficher : les
 * institutions de l'utilisateur, ses rôles dans chacune, et s'il administre la plateforme.
 */
@RestController
@RequestMapping("/api/moi")
@Tag(name = "Socle", description = "Utilisateur connecté et droits")
public class MoiController {

    private final ContexteRequete contexte;
    private final GererAutorisationsUseCase autorisations;

    public MoiController(ContexteRequete contexte, GererAutorisationsUseCase autorisations) {
        this.contexte = contexte;
        this.autorisations = autorisations;
    }

    @GetMapping
    @Operation(summary = "Utilisateur connecté, ses institutions et ses rôles")
    public Mono<MoiReponse> moi() {
        return contexte.utilisateur().flatMap(moi -> Mono.zip(
                autorisations.appartenancesDe(moi.id())
                        .map(a -> new InstitutionReponse(a.institutionId(), a.roles()))
                        .collectList(),
                autorisations.rolesPlateformeDe(moi.id()))
                .map(t -> new MoiReponse(moi.id(), moi.email(), moi.nomUtilisateur(), t.getT1(), t.getT2())));
    }

    public record MoiReponse(String id, String email, String nomUtilisateur, List<InstitutionReponse> institutions,
            Set<RolePlateforme> rolesPlateforme) {
    }

    public record InstitutionReponse(UUID institutionId, Set<RoleCampus> roles) {
    }
}
