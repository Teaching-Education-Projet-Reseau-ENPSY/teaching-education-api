package com.yowyob.teachingeducation.plateforme.application.service;

import com.yowyob.teachingeducation.plateforme.application.port.in.ConsulterTableauBordUseCase;
import com.yowyob.teachingeducation.plateforme.application.port.out.FichierRepositoryPort;
import com.yowyob.teachingeducation.plateforme.application.port.out.JournalRepositoryPort;
import com.yowyob.teachingeducation.plateforme.application.port.out.NotificationRepositoryPort;
import com.yowyob.teachingeducation.plateforme.application.port.out.SuspensionRepositoryPort;
import com.yowyob.teachingeducation.plateforme.domain.IndicateursCampus;
import com.yowyob.teachingeducation.plateforme.domain.IndicateursPlateforme;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
public class TableauBordService implements ConsulterTableauBordUseCase {

    private final ContexteRequete contexte;
    private final FichierRepositoryPort fichiers;
    private final NotificationRepositoryPort notifications;
    private final SuspensionRepositoryPort suspensions;
    private final JournalRepositoryPort journal;

    public TableauBordService(ContexteRequete contexte, FichierRepositoryPort fichiers,
            NotificationRepositoryPort notifications, SuspensionRepositoryPort suspensions,
            JournalRepositoryPort journal) {
        this.contexte = contexte;
        this.fichiers = fichiers;
        this.notifications = notifications;
        this.suspensions = suspensions;
        this.journal = journal;
    }

    @Override
    public Mono<IndicateursCampus> campus() {
        return contexte.institution().flatMap(ctx -> Mono.zip(
                fichiers.compter(ctx.institutionId()),
                notifications.compterInstitution(ctx.institutionId())
        ).map(t -> new IndicateursCampus(ctx.institutionId(), t.getT1(), t.getT2())));
    }

    @Override
    public Mono<IndicateursPlateforme> plateforme() {
        return contexte.administrateurPlateforme().flatMap(admin -> Mono.zip(
                fichiers.compterTous(),
                notifications.compterTous(),
                suspensions.compter(true),
                journal.compter()
        ).map(t -> new IndicateursPlateforme(t.getT1(), t.getT2(), t.getT3(), t.getT4())));
    }
}
