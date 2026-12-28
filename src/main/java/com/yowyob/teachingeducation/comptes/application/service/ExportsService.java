package com.yowyob.teachingeducation.comptes.application.service;

import com.yowyob.teachingeducation.comptes.ComptesProperties;
import com.yowyob.teachingeducation.comptes.application.port.in.ExporterDonneesUseCase;
import com.yowyob.teachingeducation.comptes.application.port.in.TraiterExportsUseCase;
import com.yowyob.teachingeducation.comptes.application.port.out.ArchivesExportPort;
import com.yowyob.teachingeducation.comptes.application.port.out.ConsentementRepositoryPort;
import com.yowyob.teachingeducation.comptes.application.port.out.ExportRepositoryPort;
import com.yowyob.teachingeducation.comptes.application.port.out.NotificationsComptesPort;
import com.yowyob.teachingeducation.comptes.application.port.out.SectionExportDonnees;
import com.yowyob.teachingeducation.comptes.domain.Consentement;
import com.yowyob.teachingeducation.comptes.domain.ExportDonnees;
import com.yowyob.teachingeducation.comptes.domain.Horodatage;
import com.yowyob.teachingeducation.shared.autorisation.application.port.in.GererAutorisationsUseCase;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import com.yowyob.teachingeducation.shared.securite.UtilisateurCourant;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Scheduler;
import reactor.core.scheduler.Schedulers;
import tools.jackson.databind.ObjectMapper;

/**
 * Export des données (CU02, étapes 3-4). La demande est enregistrée puis l'archive est produite en
 * tâche de fond avec l'identité lue dans le jeton : le module ne garde ni l'e-mail ni le nom.
 * Une préparation interrompue par un redémarrage passe à ECHEC au nettoyage suivant ; l'utilisateur
 * peut alors redemander l'export.
 */
@Service
public class ExportsService implements ExporterDonneesUseCase, TraiterExportsUseCase {

    /** RNF-07 : un lien de téléchargement vaut 15 minutes au plus. */
    static final Duration DUREE_LIEN = Duration.ofMinutes(15);
    private static final int LOT = 100;
    private static final Logger JOURNAL = LoggerFactory.getLogger(ExportsService.class);

    private final ContexteRequete contexte;
    private final GererAutorisationsUseCase autorisations;
    private final ExportRepositoryPort exports;
    private final ArchivesExportPort archives;
    private final ConsentementRepositoryPort consentements;
    private final NotificationsComptesPort notifications;
    private final List<SectionExportDonnees> sections;
    private final ArchiveExport archive;
    private final ComptesProperties.Exports reglages;
    private final Scheduler production;

    @Autowired
    public ExportsService(ContexteRequete contexte, GererAutorisationsUseCase autorisations,
            ExportRepositoryPort exports, ArchivesExportPort archives, ConsentementRepositoryPort consentements,
            NotificationsComptesPort notifications, List<SectionExportDonnees> sections, ObjectMapper json,
            ComptesProperties proprietes) {
        this(contexte, autorisations, exports, archives, consentements, notifications, sections, json,
                proprietes.exports(), Schedulers.boundedElastic());
    }

    /** Pour les tests : {@code production} exécute la production de l'archive. */
    public ExportsService(ContexteRequete contexte, GererAutorisationsUseCase autorisations,
            ExportRepositoryPort exports, ArchivesExportPort archives, ConsentementRepositoryPort consentements,
            NotificationsComptesPort notifications, List<SectionExportDonnees> sections, ObjectMapper json,
            ComptesProperties.Exports reglages, Scheduler production) {
        this.contexte = contexte;
        this.autorisations = autorisations;
        this.exports = exports;
        this.archives = archives;
        this.consentements = consentements;
        this.notifications = notifications;
        this.sections = List.copyOf(sections);
        this.archive = new ArchiveExport(json, reglages.conservation());
        this.reglages = reglages;
        this.production = production;
    }

    @Override
    public Mono<ExportDonnees> demander() {
        return ComptePublic.courant(contexte, autorisations).flatMap(moi -> {
            ExportDonnees demande = ExportDonnees.demande(moi.id(), Horodatage.maintenant());
            return exports.inserer(demande)
                    .flatMap(cree -> cree ? Mono.just(demande) : Mono.error(new Erreurs.Conflit("EXPORT_EN_COURS",
                            "Un export de vos données est déjà en préparation : vous serez prévenu quand il sera prêt.")))
                    // Détachée de la requête : la réponse 202 n'attend pas l'archive.
                    .doOnNext(d -> produire(d, moi).subscribeOn(production).subscribe());
        });
    }

    @Override
    public Mono<PageReponse<ExportDonnees>> lister(PageDemandee page) {
        return ComptePublic.courant(contexte, autorisations).flatMap(moi -> {
            Instant maintenant = Horodatage.maintenant();
            return PageReponse.de(exports.page(moi.id(), page).map(e -> vue(e, maintenant)),
                    exports.compter(moi.id()), page);
        });
    }

    @Override
    public Mono<ExportDonnees> consulter(UUID exportId) {
        return mien(exportId).map(e -> vue(e, Horodatage.maintenant()));
    }

    @Override
    public Mono<Lien> lien(UUID exportId) {
        return mien(exportId).flatMap(e -> switch (e.etat()) {
            case EN_PREPARATION -> Mono.error(new Erreurs.Conflit("EXPORT_NON_PRET",
                    "Votre archive est encore en préparation : vous serez prévenu quand elle sera prête."));
            case ECHEC -> Mono.error(new Erreurs.Conflit("EXPORT_ECHEC",
                    "La préparation de cette archive a échoué : demandez un nouvel export."));
            case EXPIRE -> Mono.error(new ExportExpire());
            case PRET -> e.estExpire(Horodatage.maintenant())
                    ? Mono.error(new ExportExpire())
                    : archives.lien(e.id(), DUREE_LIEN);
        });
    }

    @Override
    public Mono<Long> nettoyer() {
        Instant maintenant = Horodatage.maintenant();
        Flux<Boolean> expires = exports.echus(maintenant, LOT)
                .concatMap(id -> archives.supprimer(id).then(exports.marquerExpire(id))
                        .onErrorResume(e -> echecTache("expiration", id, e)));
        Flux<Boolean> interrompues = exports.preparationsInterrompues(maintenant.minus(reglages.preparationMax()), LOT)
                .concatMap(id -> exports.marquerEchec(id).flatMap(f -> archives.supprimer(id).thenReturn(f))
                        .onErrorResume(e -> echecTache("mise en échec", id, e)));
        return Flux.concat(expires, interrompues).filter(Boolean::booleanValue).count();
    }

    @Override
    public Mono<Long> purger(String utilisateurId) {
        return exports.nonExpires(utilisateurId)
                .concatMap(id -> archives.supprimer(id).then(exports.marquerExpire(id)))
                .filter(Boolean::booleanValue)
                .count();
    }

    /**
     * Range l'archive puis passe l'export à PRET et prévient l'utilisateur. Si l'export n'est plus en
     * préparation (compte supprimé entre-temps), l'archive est retirée. Ne lève jamais d'erreur :
     * un échec met l'export en ECHEC.
     */
    Mono<Boolean> produire(ExportDonnees demande, UtilisateurCourant moi) {
        return contenu(moi)
                .flatMap(octets -> archives.ranger(demande.id(), moi.id(), octets)
                        .then(Mono.defer(() -> exports.marquerPret(
                                demande.pret(Horodatage.maintenant(), reglages.conservation(), octets.length)))))
                .flatMap(pret -> pret
                        ? notifications.exportPret(moi.id())
                                .onErrorResume(e -> {
                                    JOURNAL.warn("Export {} prêt, notification non envoyée : {}", demande.id(), e.toString());
                                    return Mono.empty();
                                })
                                .thenReturn(true)
                        : archives.supprimer(demande.id()).thenReturn(false))
                .onErrorResume(e -> {
                    JOURNAL.warn("Production de l'export {} en échec : {}", demande.id(), e.toString());
                    return exports.marquerEchec(demande.id())
                            .then(archives.supprimer(demande.id()))
                            .onErrorResume(x -> Mono.empty())
                            .thenReturn(false);
                });
    }

    private Mono<byte[]> contenu(UtilisateurCourant moi) {
        Mono<List<Consentement>> historique =
                consentements.page(moi.id(), new PageDemandee(0, PageDemandee.TAILLE_MAX)).collectList();
        Mono<Map<String, Object>> autres = Flux.fromIterable(sections)
                .concatMap(s -> s.donnees(moi.id()).map(d -> Map.entry(s.nom(), d)))
                .collect(LinkedHashMap::new, (m, e) -> m.put(e.getKey(), e.getValue()));
        return Mono.zip(historique, autres).map(t -> archive.produire(
                new ArchiveExport.Compte(moi.id(), moi.email(), moi.nomUtilisateur(), Horodatage.maintenant()),
                t.getT1(), t.getT2()));
    }

    private Mono<ExportDonnees> mien(UUID exportId) {
        return ComptePublic.courant(contexte, autorisations)
                .flatMap(moi -> exports.trouver(exportId, moi.id()))
                .switchIfEmpty(Mono.error(new Erreurs.RessourceIntrouvable("Export introuvable.")));
    }

    /** Une archive échue est présentée EXPIRE avant même le passage de la tâche de nettoyage. */
    private static ExportDonnees vue(ExportDonnees e, Instant maintenant) {
        return e.etat() == ExportDonnees.Etat.PRET && e.estExpire(maintenant)
                ? new ExportDonnees(e.id(), e.utilisateurId(), ExportDonnees.Etat.EXPIRE, e.demandeLe(), e.pretLe(),
                        e.disponibleJusquAu(), e.tailleOctets())
                : e;
    }

    private static Mono<Boolean> echecTache(String tache, UUID id, Throwable e) {
        JOURNAL.warn("Nettoyage des exports, {} de {} en échec : {}", tache, id, e.toString());
        return Mono.just(false);
    }
}
