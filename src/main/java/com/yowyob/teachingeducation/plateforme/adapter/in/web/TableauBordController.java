package com.yowyob.teachingeducation.plateforme.adapter.in.web;

import com.yowyob.teachingeducation.plateforme.application.port.in.ConsulterTableauBordUseCase;
import com.yowyob.teachingeducation.plateforme.domain.IndicateursCampus;
import com.yowyob.teachingeducation.plateforme.domain.IndicateursPlateforme;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/api/plateforme/tableaux-de-bord")
@Tag(name = "Plateforme — tableaux de bord", description = "RF-BRD-01")
public class TableauBordController {

    private final ConsulterTableauBordUseCase tableaux;

    public TableauBordController(ConsulterTableauBordUseCase tableaux) {
        this.tableaux = tableaux;
    }

    @GetMapping("/campus")
    @Operation(summary = "Indicateurs de l'institution courante")
    public Mono<IndicateursCampusReponse> campus() {
        return tableaux.campus().map(IndicateursCampusReponse::de);
    }

    @GetMapping("/admin")
    @Operation(summary = "Indicateurs globaux (administrateur de la plateforme)")
    public Mono<IndicateursPlateformeReponse> admin() {
        return tableaux.plateforme().map(IndicateursPlateformeReponse::de);
    }

    public record IndicateursCampusReponse(UUID institutionId, long fichiers, long notifications) {
        static IndicateursCampusReponse de(IndicateursCampus i) {
            return new IndicateursCampusReponse(i.institutionId(), i.fichiers(), i.notifications());
        }
    }

    public record IndicateursPlateformeReponse(long fichiers, long notifications, long suspensionsActives,
            long actionsJournal) {
        static IndicateursPlateformeReponse de(IndicateursPlateforme i) {
            return new IndicateursPlateformeReponse(i.fichiers(), i.notifications(), i.suspensionsActives(),
                    i.actionsJournal());
        }
    }
}
