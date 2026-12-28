package com.yowyob.teachingeducation.catalogue.application;

import com.yowyob.teachingeducation.catalogue.application.port.in.CertifierUseCase.FiltreDocuments;
import com.yowyob.teachingeducation.catalogue.application.port.out.CertificationRepositoryPort;
import com.yowyob.teachingeducation.catalogue.domain.DocumentCertification;
import com.yowyob.teachingeducation.catalogue.domain.Emetteur;
import com.yowyob.teachingeducation.catalogue.domain.EtatEmetteur;
import com.yowyob.teachingeducation.catalogue.domain.RegleCertification;
import com.yowyob.teachingeducation.catalogue.domain.ResultatPublie;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Predicate;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Certification en mémoire : mêmes contrats que l'adaptateur SQL (unicité, révision, ordre des états). */
final class FausseCertification implements CertificationRepositoryPort {

    private final Map<UUID, Emetteur> emetteurs = new HashMap<>();
    private final Map<String, ResultatPublie> resultats = new LinkedHashMap<>();
    private final Map<UUID, RegleCertification> regles = new HashMap<>();
    private final Map<UUID, DocumentCertification> documents = new LinkedHashMap<>();

    @Override
    public Mono<Emetteur> emetteur(UUID institutionId) {
        return Mono.just(emetteurs.getOrDefault(institutionId, Emetteur.inconnu(institutionId)));
    }

    @Override
    public Mono<Void> enregistrerEmetteur(UUID institutionId, EtatEmetteur etat, Instant depuis) {
        Emetteur connu = emetteurs.get(institutionId);
        if (connu == null || (connu.etat() != EtatEmetteur.REVOQUEE && !connu.depuis().isAfter(depuis))) {
            emetteurs.put(institutionId, new Emetteur(institutionId, etat, depuis));
        }
        return Mono.empty();
    }

    @Override
    public Mono<Boolean> enregistrerResultat(String cle, ResultatPublie r) {
        return Mono.just(resultats.putIfAbsent(cle, r) == null);
    }

    @Override
    public Flux<String> etudiantsAvecResultats(UUID institutionId, String programmeVersionId) {
        return Flux.fromStream(resultats.values().stream()
                .filter(r -> r.institutionId().equals(institutionId) && r.programmeVersionId().equals(programmeVersionId))
                .map(ResultatPublie::etudiantId).distinct().sorted());
    }

    @Override
    public Flux<ResultatPublie> derniersResultats(UUID institutionId, String programmeVersionId, String semestreId,
            String etudiantId) {
        Map<String, ResultatPublie> parSemestre = new LinkedHashMap<>();
        resultats.values().stream()
                .filter(r -> r.institutionId().equals(institutionId) && r.programmeVersionId().equals(programmeVersionId)
                        && r.etudiantId().equals(etudiantId)
                        && (semestreId == null || semestreId.equals(r.semestreId())))
                .sorted(Comparator.comparing(ResultatPublie::recuLe))
                .forEach(r -> parSemestre.put(Objects.toString(r.semestreId(), ""), r));
        return Flux.fromIterable(parSemestre.values());
    }

    @Override
    public Mono<RegleCertification> regle(UUID coursId, UUID institutionId, int numero) {
        return Mono.justOrEmpty(regles.values().stream().filter(r -> r.coursId().equals(coursId)
                && r.institutionId().equals(institutionId) && r.numero() == numero).findFirst());
    }

    @Override
    public Mono<RegleCertification> enregistrerRegle(RegleCertification r) {
        RegleCertification existante = regles.get(r.id());
        if ((existante == null) != (r.revision() == 0)
                || (existante != null && existante.revision() != r.revision())) {
            return Mono.error(new OptimisticLockingFailureException("révision dépassée"));
        }
        RegleCertification maj = new RegleCertification(r.id(), r.coursId(), r.institutionId(), r.numero(),
                r.attestation(), r.certificat(), r.seuil(), r.programmeVersionId(), r.semestreId(), r.definiPar(),
                r.definiLe(), r.revision() + 1);
        regles.put(r.id(), maj);
        return Mono.just(maj);
    }

    @Override
    public Mono<DocumentCertification> insererDocument(DocumentCertification d) {
        boolean doublon = documents.values().stream().anyMatch(e -> e.estValide() && e.coursId().equals(d.coursId())
                && e.numero() == d.numero() && e.institutionId().equals(d.institutionId())
                && e.titulaireId().equals(d.titulaireId()) && e.type() == d.type());
        if (doublon) {
            return Mono.error(new DataIntegrityViolationException("ux_certification_document_valide"));
        }
        DocumentCertification enregistre = revision(d, 1);
        documents.put(d.id(), enregistre);
        return Mono.just(enregistre);
    }

    @Override
    public Mono<DocumentCertification> enregistrerEtatDocument(DocumentCertification d) {
        DocumentCertification existant = documents.get(d.id());
        if (existant == null || existant.revision() != d.revision()) {
            return Mono.error(new OptimisticLockingFailureException("révision dépassée"));
        }
        DocumentCertification maj = revision(d, d.revision() + 1);
        documents.put(d.id(), maj);
        return Mono.just(maj);
    }

    @Override
    public Mono<DocumentCertification> document(UUID documentId, UUID institutionId) {
        return Mono.justOrEmpty(documents.get(documentId)).filter(d -> d.institutionId().equals(institutionId));
    }

    @Override
    public Mono<DocumentCertification> parCode(String code) {
        return Mono.justOrEmpty(documents.values().stream().filter(d -> d.code().equals(code)).findFirst());
    }

    @Override
    public Mono<DocumentCertification> documentParId(UUID documentId) {
        return Mono.justOrEmpty(documents.get(documentId));
    }

    @Override
    public Flux<DocumentCertification> documents(UUID institutionId, FiltreDocuments f, PageDemandee page) {
        return Flux.fromStream(selection(institutionId, f).stream().skip(page.decalage()).limit(page.taille()));
    }

    @Override
    public Mono<Long> compterDocuments(UUID institutionId, FiltreDocuments f) {
        return Mono.just((long) selection(institutionId, f).size());
    }

    private List<DocumentCertification> selection(UUID institutionId, FiltreDocuments f) {
        Predicate<DocumentCertification> p = d -> d.institutionId().equals(institutionId)
                && (f.etat() == null || d.etat() == f.etat()) && (f.type() == null || d.type() == f.type())
                && (f.du() == null || !d.emisLe().isBefore(f.du())) && (f.au() == null || d.emisLe().isBefore(f.au()));
        return documents.values().stream().filter(p)
                .sorted(Comparator.comparing(DocumentCertification::emisLe).reversed()).toList();
    }

    @Override
    public Flux<DocumentCertification> documentsDuTitulaire(String titulaireId, PageDemandee page) {
        return Flux.fromStream(documents.values().stream().filter(d -> d.titulaireId().equals(titulaireId))
                .skip(page.decalage()).limit(page.taille()));
    }

    @Override
    public Mono<Long> compterDocumentsDuTitulaire(String titulaireId) {
        return Mono.just(documents.values().stream().filter(d -> d.titulaireId().equals(titulaireId)).count());
    }

    /** Altère un document en base (test du contrôle d'intégrité). */
    void alterer(UUID documentId, String nouveauNom) {
        DocumentCertification d = documents.get(documentId);
        documents.put(documentId, new DocumentCertification(d.id(), d.code(), d.type(), d.coursId(), d.numero(),
                d.formationTitre(), d.institutionId(), d.titulaireId(), nouveauNom, d.moyenne(), d.seuil(),
                d.etatEmetteur(), d.emisLe(), d.emisPar(), d.etat(), d.revoqueLe(), d.revoquePar(),
                d.motifRevocation(), d.empreinte(), d.revision(), d.gabarit()));
    }

    List<DocumentCertification> tous() {
        return new ArrayList<>(documents.values());
    }

    private static DocumentCertification revision(DocumentCertification d, long revision) {
        return new DocumentCertification(d.id(), d.code(), d.type(), d.coursId(), d.numero(), d.formationTitre(),
                d.institutionId(), d.titulaireId(), d.titulaireNom(), d.moyenne(), d.seuil(), d.etatEmetteur(),
                d.emisLe(), d.emisPar(), d.etat(), d.revoqueLe(), d.revoquePar(), d.motifRevocation(), d.empreinte(),
                revision, d.gabarit());
    }
}
