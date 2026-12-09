package com.yowyob.teachingeducation.plateforme.application.service;

import com.yowyob.teachingeducation.plateforme.application.port.in.ConsulterTableauBordUseCase;
import com.yowyob.teachingeducation.plateforme.application.port.out.FichierRepositoryPort;
import com.yowyob.teachingeducation.plateforme.application.port.out.JournalRepositoryPort;
import com.yowyob.teachingeducation.plateforme.application.port.out.NotificationRepositoryPort;
import com.yowyob.teachingeducation.plateforme.application.port.out.StatistiquesInstitutionPort;
import com.yowyob.teachingeducation.plateforme.application.port.out.StatistiquesVentesPort;
import com.yowyob.teachingeducation.plateforme.application.port.out.SuspensionRepositoryPort;
import com.yowyob.teachingeducation.plateforme.domain.FiltreJournal;
import com.yowyob.teachingeducation.plateforme.domain.IndicateursCampus;
import com.yowyob.teachingeducation.plateforme.domain.IndicateursPlateforme;
import com.yowyob.teachingeducation.plateforme.domain.IndicateursVendeur;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
public class TableauBordService implements ConsulterTableauBordUseCase {

    private final ContexteRequete contexte;
    private final FichierRepositoryPort fichiers;
    private final NotificationRepositoryPort notifications;
    private final SuspensionRepositoryPort suspensions;
    private final JournalRepositoryPort journal;
    private final StatistiquesInstitutionPort statsInstitution;
    private final StatistiquesVentesPort statsVentes;

    public TableauBordService(ContexteRequete contexte, FichierRepositoryPort fichiers,
            NotificationRepositoryPort notifications, SuspensionRepositoryPort suspensions,
            JournalRepositoryPort journal, StatistiquesInstitutionPort statsInstitution,
            StatistiquesVentesPort statsVentes) {
        this.contexte = contexte;
        this.fichiers = fichiers;
        this.notifications = notifications;
        this.suspensions = suspensions;
        this.journal = journal;
        this.statsInstitution = statsInstitution;
        this.statsVentes = statsVentes;
    }

    @Override
    public Mono<IndicateursCampus> campus(Instant debut, Instant fin) {
        Instant[] p = periode(debut, fin);
        return contexte.institution(RoleCampus.ADMINISTRATEUR).flatMap(ctx -> Mono.zip(
                statsInstitution.inscrits(ctx.institutionId(), p[0], p[1]),
                statsInstitution.comptesActives(ctx.institutionId(), p[0], p[1]),
                statsInstitution.etudiantsActifs(ctx.institutionId(), p[0], p[1])
        ).map(t -> new IndicateursCampus(ctx.institutionId(), p[0], p[1], t.getT1(), t.getT2(), t.getT3())));
    }

    @Override
    public Mono<IndicateursVendeur> vendeur(Instant debut, Instant fin) {
        Instant[] p = periode(debut, fin);
        return contexte.utilisateur().flatMap(moi -> Mono.zip(
                statsVentes.nombreVentes(moi.id(), p[0], p[1]),
                statsVentes.revenus(moi.id(), p[0], p[1])
        ).map(t -> new IndicateursVendeur(moi.id(), p[0], p[1], t.getT1(), t.getT2())));
    }

    @Override
    public Mono<IndicateursPlateforme> plateforme() {
        return contexte.administrateurPlateforme().flatMap(admin -> Mono.zip(
                fichiers.compterTous(),
                notifications.compterTous(),
                suspensions.compter(true),
                journal.compter(new FiltreJournal(null, null, null, null, null))
        ).map(t -> new IndicateursPlateforme(t.getT1(), t.getT2(), t.getT3(), t.getT4())));
    }

    private static Instant[] periode(Instant debut, Instant fin) {
        Instant f = fin == null ? Instant.now() : fin;
        Instant d = debut == null ? f.minus(30, ChronoUnit.DAYS) : debut;
        return new Instant[] {d, f};
    }
}
