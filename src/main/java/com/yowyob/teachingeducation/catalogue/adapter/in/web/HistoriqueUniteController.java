package com.yowyob.teachingeducation.catalogue.adapter.in.web;

import com.yowyob.teachingeducation.catalogue.application.port.in.HistoriqueUniteUseCase;
import com.yowyob.teachingeducation.catalogue.application.port.in.HistoriqueUniteUseCase.EntreeHistorique;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/** Versions datées d'une unité et notes de version (TE-08-11). */
@RestController
@Tag(name = "Catalogue — édition")
public class HistoriqueUniteController {

    private final HistoriqueUniteUseCase historique;

    public HistoriqueUniteController(HistoriqueUniteUseCase historique) {
        this.historique = historique;
    }

    @PutMapping("/api/catalogue/cours/{coursId}/unites/{uniteId}/note-de-version")
    @Operation(summary = "Écrire la note de version de l'unité dans la version en travail")
    public Mono<EntreeHistorique> noter(@PathVariable UUID coursId, @PathVariable UUID uniteId,
            @Valid @RequestBody NoteRequete r) {
        return historique.noter(coursId, uniteId, r.note());
    }

    @GetMapping("/api/catalogue/cours/{coursId}/unites/{uniteId}/historique")
    @Operation(summary = "Versions du cours qui contiennent l'unité, avec dates, changements et notes")
    public Mono<List<EntreeHistorique>> historique(@PathVariable UUID coursId, @PathVariable UUID uniteId) {
        return historique.historique(coursId, uniteId);
    }

    public record NoteRequete(@NotBlank(message = "La note est obligatoire.")
            @Size(max = HistoriqueUniteUseCase.NOTE_MAX) String note) {
    }
}
