package com.yowyob.teachingeducation.exemple.adapter.in.web;

import com.yowyob.teachingeducation.exemple.application.port.in.GererMemosUseCase;
import com.yowyob.teachingeducation.exemple.domain.Memo;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/**
 * Contrôleur mince : il valide la forme de la requête, convertit, et délègue. Aucune règle métier
 * ni contrôle de droit ici : ils sont dans le service, pour valoir aussi hors de l'API REST.
 *
 * Toutes les routes exigent un jeton et l'en-tête X-Institution-Id.
 */
@RestController
@RequestMapping("/api/exemple/memos")
@Tag(name = "Exemple", description = "Module modèle : mémos d'une institution (à supprimer avant la recette)")
public class MemoController {

    private final GererMemosUseCase memos;

    public MemoController(GererMemosUseCase memos) {
        this.memos = memos;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Créer un mémo (formateur ou administrateur)")
    public Mono<MemoReponse> creer(@Valid @RequestBody CreerMemoRequete requete) {
        return memos.creer(new GererMemosUseCase.CreerMemoCommande(requete.titre(), requete.contenu()))
                .map(MemoReponse::de);
    }

    @GetMapping
    @Operation(summary = "Lister les mémos de l'institution")
    public Mono<PageReponse<MemoReponse>> lister(@RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer taille) {
        return memos.lister(PageDemandee.de(page, taille)).map(p -> p.map(MemoReponse::de));
    }

    @GetMapping("/{memoId}")
    @Operation(summary = "Consulter un mémo")
    public Mono<MemoReponse> consulter(@PathVariable UUID memoId) {
        return memos.consulter(memoId).map(MemoReponse::de);
    }

    @DeleteMapping("/{memoId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Supprimer un mémo (auteur ou administrateur)")
    public Mono<Void> supprimer(@PathVariable UUID memoId) {
        return memos.supprimer(memoId);
    }

    /** Ce que le client envoie : jamais l'institution ni l'auteur, déduits du contexte. */
    public record CreerMemoRequete(
            @NotBlank(message = "Le titre est obligatoire.") @Size(max = Memo.TITRE_MAX) String titre,
            @Size(max = Memo.CONTENU_MAX) String contenu) {
    }

    /** Ce que le client reçoit : on n'expose jamais l'entité ni le domaine directement. */
    public record MemoReponse(UUID id, String titre, String contenu, String auteurId, Instant creeLe) {
        static MemoReponse de(Memo m) {
            return new MemoReponse(m.id(), m.titre(), m.contenu(), m.auteurId(), m.creeLe());
        }
    }
}
