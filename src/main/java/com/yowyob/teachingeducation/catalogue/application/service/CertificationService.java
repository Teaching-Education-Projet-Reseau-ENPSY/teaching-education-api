package com.yowyob.teachingeducation.catalogue.application.service;

import static com.yowyob.teachingeducation.catalogue.application.service.Traductions.traduire;

import com.yowyob.teachingeducation.catalogue.application.evenement.DocumentEmis;
import com.yowyob.teachingeducation.catalogue.application.evenement.DocumentRevoque;
import com.yowyob.teachingeducation.catalogue.application.port.in.CertifierUseCase;
import com.yowyob.teachingeducation.catalogue.application.port.out.CertificationRepositoryPort;
import com.yowyob.teachingeducation.catalogue.application.port.out.CoursRepositoryPort;
import com.yowyob.teachingeducation.catalogue.application.port.out.EtatInstitutionsPort;
import com.yowyob.teachingeducation.catalogue.application.port.out.JournalPort;
import com.yowyob.teachingeducation.catalogue.application.port.out.MandatsCertificationPort;
import com.yowyob.teachingeducation.catalogue.application.port.out.ProgressionPort;
import com.yowyob.teachingeducation.catalogue.application.port.out.ResultatsDefinitifsPort;
import com.yowyob.teachingeducation.catalogue.domain.Cours;
import com.yowyob.teachingeducation.catalogue.domain.DocumentCertification;
import com.yowyob.teachingeducation.catalogue.domain.DocumentPdf;
import com.yowyob.teachingeducation.catalogue.domain.Emetteur;
import com.yowyob.teachingeducation.catalogue.domain.EtatEmetteur;
import com.yowyob.teachingeducation.catalogue.domain.RegleCertification;
import com.yowyob.teachingeducation.catalogue.domain.ResultatPublie;
import com.yowyob.teachingeducation.catalogue.domain.TypeDocument;
import com.yowyob.teachingeducation.catalogue.domain.Unite;
import com.yowyob.teachingeducation.catalogue.domain.VersionCours;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.evenement.EvenementAPublier;
import com.yowyob.teachingeducation.shared.evenement.PublicationEvenements;
import com.yowyob.teachingeducation.shared.securite.ContexteInstitution;
import com.yowyob.teachingeducation.shared.securite.ContexteRequete;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.web.PageReponse;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Règles, éligibilité, délivrance et révocation (CU41 à CU43). Toutes les opérations, sauf
 * {@link #mesDocuments}, se font dans l'institution courante, par son administrateur.
 */
@Service
public class CertificationService implements CertifierUseCase {

    static final String DOCUMENT_EMIS = "certification.document.emis";
    static final String DOCUMENT_REVOQUE = "certification.document.revoque";

    private final ContexteRequete contexte;
    private final CoursRepositoryPort cours;
    private final CertificationRepositoryPort depot;
    private final ProgressionPort progression;
    private final MandatsCertificationPort mandats;
    private final PublicationEvenements evenements;
    private final JournalPort journal;
    private final EtatInstitutionsPort institutions;
    private final ResultatsDefinitifsPort resultatsM5;

    public CertificationService(ContexteRequete contexte, CoursRepositoryPort cours, CertificationRepositoryPort depot,
            ProgressionPort progression, MandatsCertificationPort mandats, PublicationEvenements evenements,
            JournalPort journal, EtatInstitutionsPort institutions, ResultatsDefinitifsPort resultatsM5) {
        this.institutions = institutions;
        this.resultatsM5 = resultatsM5;
        this.contexte = contexte;
        this.cours = cours;
        this.depot = depot;
        this.progression = progression;
        this.mandats = mandats;
        this.evenements = evenements;
        this.journal = journal;
    }

    // ------------------------------------------------------------------ règles

    @Override
    @Transactional
    public Mono<RegleCertification> definirRegle(UUID coursId, RegleCommande c) {
        return traduire(certifiable(coursId).flatMap(cv -> exigerHabilite(cv.ctx().institutionId())
                .then(depot.regle(coursId, cv.ctx().institutionId(), cv.version().numero()))
                .map(existante -> {
                    if (c.revision() != null && c.revision() != existante.revision()) {
                        throw new Erreurs.Conflit("REVISION_DEPASSEE",
                                "La règle a changé depuis votre lecture : rechargez-la.");
                    }
                    return existante.redefinir(c.attestation(), c.certificat(), c.seuil(), c.programmeVersionId(),
                            c.semestreId(), cv.ctx().utilisateurId(), Instant.now());
                })
                .switchIfEmpty(Mono.fromSupplier(() -> new RegleCertification(UUID.randomUUID(), coursId,
                        cv.ctx().institutionId(), cv.version().numero(), c.attestation(), c.certificat(), c.seuil(),
                        c.programmeVersionId(), c.semestreId(), cv.ctx().utilisateurId(), Instant.now(), 0L)))
                .flatMap(depot::enregistrerRegle)
                .flatMap(r -> journal.journaliser(cv.ctx().utilisateurId(), "CERTIFICATION_REGLE_DEFINIE", coursId,
                        "version " + r.numero()).thenReturn(r))));
    }

    @Override
    @Transactional(readOnly = true)
    public Mono<RegleCertification> regle(UUID coursId) {
        return traduire(certifiable(coursId).flatMap(cv -> regleDe(cv)));
    }

    // ------------------------------------------------------------------ éligibilité

    @Override
    public Flux<Eligible> eligibles(UUID coursId, TypeDocument type) {
        return traduire(certifiable(coursId).flatMap(cv -> regleDe(cv).map(r -> new Contexte(cv, r))))
                .flatMapMany(x -> {
                    if (!x.regle().couvre(type)) {
                        return Flux.error(typeNonPrevu());
                    }
                    // M8 ne liste pas les apprenants d'un cours : les candidats sont les étudiants connus
                    // par leurs résultats M5 ; tout autre titulaire se délivre nominativement (emettre).
                    String programme = x.regle().programmeVersionId();
                    Flux<String> candidats = programme == null ? Flux.empty()
                            : depot.etudiantsAvecResultats(x.regle().institutionId(), programme);
                    return candidats.concatMap(apprenant -> eligibilite(x, type, apprenant)
                            .map(m -> new Eligible(apprenant, m.signum() < 0 ? null : m)));
                });
    }

    /**
     * Éligibilité (TE-14-02) : unités obligatoires terminées ; pour un certificat, résultats publiés
     * tous valides et au seuil. Renvoie la moyenne retenue (-1 pour une attestation), vide si non éligible.
     */
    private Mono<BigDecimal> eligibilite(Contexte x, TypeDocument type, String apprenant) {
        return progression.aTermine(apprenant, x.cv().cours().id(), unites(x.cv().version(), true),
                        unites(x.cv().version(), false))
                .flatMap(termine -> termine ? moyenneSiReussi(x, type, apprenant) : Mono.empty());
    }

    private Mono<BigDecimal> moyenneSiReussi(Contexte x, TypeDocument type, String apprenant) {
        if (type == TypeDocument.ATTESTATION_SUIVI) {
            return Mono.just(BigDecimal.ONE.negate());
        }
        RegleCertification r = x.regle();
        return depot.derniersResultats(r.institutionId(), r.programmeVersionId(), r.semestreId(), apprenant)
                .collectList()
                .flatMap(miroir -> !miroir.isEmpty() || r.semestreId() == null ? Mono.just(miroir)
                        // aucun événement reçu (résultats publiés avant le déploiement) : lu chez M5
                        : resultatsM5.definitif(r.institutionId(), apprenant, r.programmeVersionId(), r.semestreId())
                                .map(List::of).defaultIfEmpty(List.of()))
                .flatMap(resultats -> {
                    boolean reussi = !resultats.isEmpty() && resultats.stream()
                            .allMatch(res -> res.valide() && res.moyenne().compareTo(r.seuil()) >= 0);
                    return reussi ? Mono.just(moyenne(resultats)) : Mono.empty();
                });
    }

    private static BigDecimal moyenne(List<ResultatPublie> resultats) {
        BigDecimal somme = resultats.stream().map(ResultatPublie::moyenne).reduce(BigDecimal.ZERO, BigDecimal::add);
        return somme.divide(BigDecimal.valueOf(resultats.size()), 2, RoundingMode.HALF_UP);
    }

    private static Set<UUID> unites(VersionCours v, boolean obligatoiresSeulement) {
        return v.sections().stream().flatMap(s -> s.unites().stream())
                .filter(u -> !obligatoiresSeulement || u.obligatoire()).map(Unite::id)
                .collect(Collectors.toUnmodifiableSet());
    }

    // ------------------------------------------------------------------ délivrance et révocation

    @Override
    @Transactional
    public Mono<DocumentCertification> emettre(UUID coursId, EmissionCommande c) {
        if (c.type() == null || c.titulaireId() == null || c.titulaireId().isBlank() || c.titulaireId().length() > 64) {
            return Mono.error(new Erreurs.RequeteInvalide("EMISSION_INVALIDE",
                    "Le type de document et le titulaire sont obligatoires."));
        }
        String titulaire = c.titulaireId().strip();
        Instant maintenant = Instant.now();
        return traduire(certifiable(coursId).flatMap(cv -> regleDe(cv).map(r -> new Contexte(cv, r)))
                .flatMap(x -> {
                    if (!x.regle().couvre(c.type())) {
                        return Mono.error(typeNonPrevu());
                    }
                    return exigerHabilite(x.regle().institutionId())
                            .flatMap(emetteur -> eligibilite(x, c.type(), titulaire)
                                    .switchIfEmpty(Mono.error(() -> new Erreurs.RegleMetier("NON_ELIGIBLE",
                                            "Ce titulaire ne remplit pas les conditions du document.")))
                                    .map(moyenne -> DocumentCertification.nouveau(c.type(), x.regle(),
                                            x.cv().version().titre(), titulaire, c.nomTitulaire(),
                                            moyenne.signum() < 0 ? null : moyenne, emetteur.etat(),
                                            x.cv().ctx().utilisateurId(), maintenant)))
                            .map(d -> d.avecEmpreinte(DocumentPdf.empreinte(DocumentPdf.generer(d))))
                            .flatMap(depot::insererDocument)
                            .flatMap(d -> journal.journaliser(d.emisPar(), "CERTIFICATION_DOCUMENT_EMIS", coursId,
                                            d.type() + " " + d.id())
                                    .then(evenements.publier(EvenementAPublier.de(DOCUMENT_EMIS,
                                            "document-emis:" + d.id(), d.institutionId(),
                                            new DocumentEmis(d.id(), d.type().name(), d.coursId(), d.numero(),
                                                    d.institutionId(), d.titulaireId(), d.emisLe()))))
                                    .thenReturn(d));
                }));
    }

    @Override
    @Transactional
    public Mono<DocumentCertification> revoquer(UUID documentId, String motif) {
        return traduire(administrateur().flatMap(ctx -> trouver(documentId, ctx)
                .map(d -> d.revoquer(motif, ctx.utilisateurId(), Instant.now()))
                .flatMap(depot::enregistrerEtatDocument)
                .flatMap(d -> journal.journaliser(ctx.utilisateurId(), "CERTIFICATION_DOCUMENT_REVOQUE", d.coursId(),
                                d.id() + " : " + d.motifRevocation())
                        .then(evenements.publier(EvenementAPublier.de(DOCUMENT_REVOQUE, "document-revoque:" + d.id(),
                                d.institutionId(), new DocumentRevoque(d.id(), d.type().name(), d.coursId(),
                                        d.numero(), d.institutionId(), d.titulaireId(), d.motifRevocation(),
                                        d.revoqueLe()))))
                        .thenReturn(d))));
    }

    @Override
    @Transactional(readOnly = true)
    public Mono<DocumentCertification> document(UUID documentId) {
        return traduire(administrateur().flatMap(ctx -> trouver(documentId, ctx)));
    }

    @Override
    @Transactional(readOnly = true)
    public Mono<PageReponse<DocumentCertification>> documents(FiltreDocuments filtre, PageDemandee page) {
        FiltreDocuments f = filtre == null ? new FiltreDocuments(null, null, null, null) : filtre;
        return administrateur().flatMap(ctx -> PageReponse.de(depot.documents(ctx.institutionId(), f, page),
                depot.compterDocuments(ctx.institutionId(), f), page));
    }

    @Override
    @Transactional(readOnly = true)
    public Mono<PageReponse<DocumentCertification>> mesDocuments(PageDemandee page) {
        return contexte.utilisateur().flatMap(moi -> PageReponse.de(depot.documentsDuTitulaire(moi.id(), page),
                depot.compterDocumentsDuTitulaire(moi.id()), page));
    }

    // ------------------------------------------------------------------ contrôles

    private record CoursCertifiable(ContexteInstitution ctx, Cours cours, VersionCours version) {
    }

    private record Contexte(CoursCertifiable cv, RegleCertification regle) {
    }

    private Mono<ContexteInstitution> administrateur() {
        return contexte.institution(RoleCampus.ADMINISTRATEUR);
    }

    /**
     * Cours que l'institution courante peut certifier, avec sa version publiée : un de ses cours de
     * campus, ou un cours public publié sous mandat (TE-14-52). Tout autre cours est introuvable.
     */
    private Mono<CoursCertifiable> certifiable(UUID coursId) {
        return administrateur().flatMap(ctx -> cours.trouverCours(coursId)
                .filterWhen(c -> c.estDuCampus() ? Mono.just(ctx.institutionId().equals(c.institutionId()))
                        : mandats.aMandat(ctx.institutionId(), c.id(), Instant.now()))
                .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Cours introuvable.")))
                .flatMap(c -> cours.versionPubliee(coursId)
                        .switchIfEmpty(Mono.error(() -> new Erreurs.RegleMetier("VERSION_NON_PUBLIEE",
                                "Seule une version publiée se certifie.")))
                        .map(v -> new CoursCertifiable(ctx, c, v))));
    }

    private Mono<RegleCertification> regleDe(CoursCertifiable cv) {
        return depot.regle(cv.cours().id(), cv.ctx().institutionId(), cv.version().numero())
                .switchIfEmpty(Mono.error(() -> new Erreurs.RegleMetier("COURS_NON_CERTIFIANT",
                        "Aucune règle de certification pour la version publiée de ce cours.")));
    }

    /** TE-14-03 : seule une institution vérifiée définit des règles et délivre. */
    private Mono<Emetteur> exigerHabilite(UUID institutionId) {
        return Emetteurs.courant(depot, institutions, institutionId)
                // état lu chez M3 : gardé dans le miroir (daté de l'origine, tout événement réel le remplace),
                // pour que le badge « certifiante » du catalogue public le voie aussi
                .flatMap(e -> e.depuis() != null || e.etat() == EtatEmetteur.INCONNUE ? Mono.just(e)
                        : depot.enregistrerEmetteur(institutionId, e.etat(), Instant.EPOCH).thenReturn(e))
                .flatMap(e -> e.etat().habilite() ? Mono.just(e)
                : Mono.error(new Erreurs.RegleMetier("EMETTEUR_NON_HABILITE",
                        "L'institution doit être vérifiée pour certifier (état : " + e.etat() + ").")));
    }

    private Mono<DocumentCertification> trouver(UUID documentId, ContexteInstitution ctx) {
        return depot.document(documentId, ctx.institutionId())
                .switchIfEmpty(Mono.error(() -> new Erreurs.RessourceIntrouvable("Document introuvable.")));
    }

    private static Erreurs.RegleMetier typeNonPrevu() {
        return new Erreurs.RegleMetier("TYPE_NON_PREVU", "La règle de ce cours ne prévoit pas ce document.");
    }
}
