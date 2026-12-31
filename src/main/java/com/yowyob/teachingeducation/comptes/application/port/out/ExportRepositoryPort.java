package com.yowyob.teachingeducation.comptes.application.port.out;

import com.yowyob.teachingeducation.comptes.domain.ExportDonnees;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import java.time.Instant;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface ExportRepositoryPort {

    /** Faux si l'utilisateur a déjà une demande en préparation (une seule à la fois). */
    Mono<Boolean> inserer(ExportDonnees export);

    /** Vide si l'export n'existe pas ou appartient à un autre utilisateur. */
    Mono<ExportDonnees> trouver(UUID exportId, String utilisateurId);

    /** Plus récents d'abord. */
    Flux<ExportDonnees> page(String utilisateurId, PageDemandee page);

    Mono<Long> compter(String utilisateurId);

    /** Conditionnel : faux si l'export n'est plus en préparation. */
    Mono<Boolean> marquerPret(ExportDonnees pret);

    /** Conditionnel : faux si l'export n'est plus en préparation. */
    Mono<Boolean> marquerEchec(UUID exportId);

    /** Conditionnel : faux si l'export est déjà expiré. */
    Mono<Boolean> marquerExpire(UUID exportId);

    /** Exports prêts dont l'échéance est passée. */
    Flux<UUID> echus(Instant maintenant, int lot);

    /** Exports restés en préparation depuis avant {@code avant}. */
    Flux<UUID> preparationsInterrompues(Instant avant, int lot);

    /** Exports PRET d'un utilisateur, échus ou non. */
    Flux<UUID> prets(String utilisateurId);

    /** Exports d'un utilisateur qui ne sont pas encore expirés. */
    Flux<UUID> nonExpires(String utilisateurId);
}
