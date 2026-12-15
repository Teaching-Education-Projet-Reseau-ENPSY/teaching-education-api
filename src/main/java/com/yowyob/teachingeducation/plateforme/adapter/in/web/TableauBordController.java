package com.yowyob.teachingeducation.plateforme.adapter.in.web;

import com.yowyob.teachingeducation.plateforme.application.port.in.ConsulterTableauBordUseCase;
import com.yowyob.teachingeducation.plateforme.domain.IndicateursCampus;
import com.yowyob.teachingeducation.plateforme.domain.IndicateursPlateforme;
import com.yowyob.teachingeducation.plateforme.domain.IndicateursVendeur;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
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
    @Operation(summary = "Inscrits, comptes activés, étudiants actifs sur une période")
    public Mono<IndicateursCampusReponse> campus(@RequestParam(required = false) Instant debut,
            @RequestParam(required = false) Instant fin) {
        return tableaux.campus(debut, fin).map(IndicateursCampusReponse::de);
    }

    @GetMapping("/vendeur")
    @Operation(summary = "Ventes et revenus du vendeur connecté sur une période")
    public Mono<IndicateursVendeurReponse> vendeur(@RequestParam(required = false) Instant debut,
            @RequestParam(required = false) Instant fin) {
        return tableaux.vendeur(debut, fin).map(IndicateursVendeurReponse::de);
    }

    @GetMapping("/admin")
    public Mono<IndicateursPlateformeReponse> admin() {
        return tableaux.plateforme().map(IndicateursPlateformeReponse::de);
    }

    public record IndicateursCampusReponse(UUID institutionId, Instant debut, Instant fin, long inscrits,
            long comptesActives, long etudiantsActifs) {
        static IndicateursCampusReponse de(IndicateursCampus i) {
            return new IndicateursCampusReponse(i.institutionId(), i.debut(), i.fin(), i.inscrits(),
                    i.comptesActives(), i.etudiantsActifs());
        }
    }

    public record IndicateursVendeurReponse(String vendeurId, Instant debut, Instant fin, long ventes,
            BigDecimal revenus) {
        static IndicateursVendeurReponse de(IndicateursVendeur i) {
            return new IndicateursVendeurReponse(i.vendeurId(), i.debut(), i.fin(), i.ventes(), i.revenus());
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
