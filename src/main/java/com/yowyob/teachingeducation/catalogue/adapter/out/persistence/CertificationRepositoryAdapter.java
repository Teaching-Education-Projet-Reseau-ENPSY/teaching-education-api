package com.yowyob.teachingeducation.catalogue.adapter.out.persistence;

import com.yowyob.teachingeducation.catalogue.application.port.in.CertifierUseCase.FiltreDocuments;
import com.yowyob.teachingeducation.catalogue.application.port.out.CertificationRepositoryPort;
import com.yowyob.teachingeducation.catalogue.domain.DocumentCertification;
import com.yowyob.teachingeducation.catalogue.domain.Emetteur;
import com.yowyob.teachingeducation.catalogue.domain.EtatDocument;
import com.yowyob.teachingeducation.catalogue.domain.EtatEmetteur;
import com.yowyob.teachingeducation.catalogue.domain.RegleCertification;
import com.yowyob.teachingeducation.catalogue.domain.ResultatPublie;
import com.yowyob.teachingeducation.catalogue.domain.TypeDocument;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import io.r2dbc.spi.Row;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Tables {@code certification_*} en SQL explicite. Règles et documents sont lus dans UNE
 * institution, sauf {@link #parCode} (vérification publique), {@link #documentParId} (notification)
 * et les documents d'un titulaire. Verrou optimiste par la colonne {@code revision}.
 */
@Repository
class CertificationRepositoryAdapter implements CertificationRepositoryPort {

    private final DatabaseClient base;

    CertificationRepositoryAdapter(DatabaseClient base) {
        this.base = base;
    }

    // ------------------------------------------------------------------ émetteurs

    @Override
    public Mono<Emetteur> emetteur(UUID institutionId) {
        return base.sql("SELECT etat, depuis FROM certification_emetteur WHERE institution_id = :i")
                .bind("i", institutionId)
                .map((row, meta) -> new Emetteur(institutionId, EtatEmetteur.valueOf(row.get("etat", String.class)),
                        depuis(row.get("depuis", Instant.class))))
                .one().defaultIfEmpty(Emetteur.inconnu(institutionId));
    }

    /** Un état lu chez M3 est gardé daté de l'origine (voir CertificationService) : sans date connue. */
    private static Instant depuis(Instant valeur) {
        return Instant.EPOCH.equals(valeur) ? null : valeur;
    }

    @Override
    public Mono<Void> enregistrerEmetteur(UUID institutionId, EtatEmetteur etat, Instant depuis) {
        // Un état plus ancien que l'état connu est ignoré (événements reçus dans le désordre) ; une
        // révocation est définitive.
        return base.sql("INSERT INTO certification_emetteur (institution_id, etat, depuis) VALUES (:i, :e, :d) "
                        + "ON CONFLICT (institution_id) DO UPDATE SET etat = EXCLUDED.etat, depuis = EXCLUDED.depuis "
                        + "WHERE certification_emetteur.etat <> 'REVOQUEE' "
                        + "AND certification_emetteur.depuis <= EXCLUDED.depuis")
                .bind("i", institutionId).bind("e", etat.name()).bind("d", depuis)
                .then();
    }

    // ------------------------------------------------------------------ résultats

    @Override
    public Mono<Boolean> enregistrerResultat(String cle, ResultatPublie r) {
        return Parametres.de().avec("id", UUID.randomUUID()).avec("cle", cle).avec("i", r.institutionId())
                .avec("e", r.etudiantId()).avec("p", r.programmeVersionId()).avec("s", r.semestreId(), String.class)
                .avec("m", r.moyenne()).avec("c", r.creditsAcquis(), Integer.class).avec("v", r.valide())
                .avec("r", r.recuLe())
                .lier(base.sql("INSERT INTO certification_resultat (id, cle_evenement, institution_id, etudiant_id, "
                        + "programme_version_id, semestre_id, moyenne, credits, valide, recu_le) "
                        + "VALUES (:id, :cle, :i, :e, :p, :s, :m, :c, :v, :r) ON CONFLICT (cle_evenement) DO NOTHING"))
                .fetch().rowsUpdated().map(n -> n > 0);
    }

    @Override
    public Flux<ResultatPublie> derniersResultats(UUID institutionId, String programmeVersionId, String semestreId,
            String etudiantId) {
        String semestre = semestreId == null ? "" : " AND semestre_id = :s ";
        Parametres p = Parametres.de().avec("i", institutionId).avec("p", programmeVersionId).avec("e", etudiantId);
        if (semestreId != null) {
            p = p.avec("s", semestreId);
        }
        return p.lier(base.sql("SELECT DISTINCT ON (coalesce(semestre_id, '')) * FROM certification_resultat "
                        + "WHERE institution_id = :i AND programme_version_id = :p AND etudiant_id = :e" + semestre
                        + " ORDER BY coalesce(semestre_id, ''), recu_le DESC, id"))
                .map((row, meta) -> new ResultatPublie(row.get("institution_id", UUID.class),
                        row.get("etudiant_id", String.class), row.get("programme_version_id", String.class),
                        row.get("semestre_id", String.class), row.get("moyenne", BigDecimal.class),
                        row.get("credits", Integer.class), Boolean.TRUE.equals(row.get("valide", Boolean.class)),
                        row.get("recu_le", Instant.class)))
                .all();
    }

    // ------------------------------------------------------------------ règles

    @Override
    public Flux<String> etudiantsAvecResultats(UUID institutionId, String programmeVersionId) {
        return base.sql("SELECT DISTINCT etudiant_id FROM certification_resultat "
                        + "WHERE institution_id = :i AND programme_version_id = :p ORDER BY etudiant_id")
                .bind("i", institutionId).bind("p", programmeVersionId)
                .map((row, meta) -> row.get("etudiant_id", String.class)).all();
    }

    @Override
    public Mono<RegleCertification> regle(UUID coursId, UUID institutionId, int numero) {
        return base.sql("SELECT * FROM certification_regle WHERE cours_id = :c AND institution_id = :i AND numero = :n")
                .bind("c", coursId).bind("i", institutionId).bind("n", numero)
                .map((row, meta) -> regle(row)).one();
    }

    @Override
    public Mono<RegleCertification> enregistrerRegle(RegleCertification r) {
        Parametres p = Parametres.de().avec("id", r.id()).avec("c", r.coursId()).avec("i", r.institutionId())
                .avec("n", r.numero()).avec("a", r.attestation()).avec("ce", r.certificat())
                .avec("s", r.seuil(), BigDecimal.class).avec("p", r.programmeVersionId(), String.class)
                .avec("se", r.semestreId(), String.class).avec("par", r.definiPar()).avec("le", r.definiLe());
        if (r.revision() != 0) {
            p = p.avec("rev", r.revision());
        }
        String sql = r.revision() == 0
                ? "INSERT INTO certification_regle (id, cours_id, institution_id, numero, attestation, certificat, "
                        + "seuil, programme_version_id, semestre_id, defini_par, defini_le, revision) "
                        + "VALUES (:id, :c, :i, :n, :a, :ce, :s, :p, :se, :par, :le, 1)"
                : "UPDATE certification_regle SET attestation = :a, certificat = :ce, seuil = :s, "
                        + "programme_version_id = :p, semestre_id = :se, defini_par = :par, defini_le = :le, "
                        + "revision = revision + 1 WHERE id = :id AND institution_id = :i AND revision = :rev";
        return p.lier(base.sql(sql)).fetch().rowsUpdated().flatMap(n -> n == 0
                ? Mono.error(new OptimisticLockingFailureException("Règle modifiée entre-temps."))
                : Mono.just(new RegleCertification(r.id(), r.coursId(), r.institutionId(), r.numero(), r.attestation(),
                        r.certificat(), r.seuil(), r.programmeVersionId(), r.semestreId(), r.definiPar(), r.definiLe(),
                        r.revision() + 1)));
    }

    private static RegleCertification regle(Row row) {
        return new RegleCertification(row.get("id", UUID.class), row.get("cours_id", UUID.class),
                row.get("institution_id", UUID.class), row.get("numero", Integer.class),
                Boolean.TRUE.equals(row.get("attestation", Boolean.class)),
                Boolean.TRUE.equals(row.get("certificat", Boolean.class)), row.get("seuil", BigDecimal.class),
                row.get("programme_version_id", String.class), row.get("semestre_id", String.class),
                row.get("defini_par", String.class), row.get("defini_le", Instant.class),
                row.get("revision", Long.class));
    }

    // ------------------------------------------------------------------ documents

    @Override
    public Mono<DocumentCertification> insererDocument(DocumentCertification d) {
        return Parametres.de().avec("id", d.id()).avec("code", d.code()).avec("t", d.type().name())
                .avec("c", d.coursId()).avec("n", d.numero()).avec("ft", d.formationTitre()).avec("i", d.institutionId())
                .avec("ti", d.titulaireId()).avec("tn", d.titulaireNom()).avec("m", d.moyenne(), BigDecimal.class)
                .avec("s", d.seuil(), BigDecimal.class).avec("ee", d.etatEmetteur().name()).avec("el", d.emisLe())
                .avec("ep", d.emisPar()).avec("e", d.etat().name()).avec("em", d.empreinte()).avec("g", d.gabarit())
                .lier(base.sql("INSERT INTO certification_document (id, code, type, cours_id, numero, formation_titre, "
                        + "institution_id, titulaire_id, titulaire_nom, moyenne, seuil, etat_emetteur, emis_le, emis_par, "
                        + "etat, empreinte, revision, gabarit) VALUES (:id, :code, :t, :c, :n, :ft, :i, :ti, :tn, :m, :s, "
                        + ":ee, :el, :ep, :e, :em, 1, :g)"))
                .then().thenReturn(avecRevision(d, 1));
    }

    @Override
    public Mono<DocumentCertification> enregistrerEtatDocument(DocumentCertification d) {
        return Parametres.de().avec("id", d.id()).avec("i", d.institutionId()).avec("e", d.etat().name())
                .avec("rl", d.revoqueLe(), Instant.class).avec("rp", d.revoquePar(), String.class)
                .avec("mo", d.motifRevocation(), String.class).avec("rev", d.revision())
                .lier(base.sql("UPDATE certification_document SET etat = :e, revoque_le = :rl, revoque_par = :rp, "
                        + "motif_revocation = :mo, revision = revision + 1 "
                        + "WHERE id = :id AND institution_id = :i AND revision = :rev"))
                .fetch().rowsUpdated().flatMap(n -> n == 0
                        ? Mono.error(new OptimisticLockingFailureException("Document modifié entre-temps."))
                        : Mono.just(avecRevision(d, d.revision() + 1)));
    }

    @Override
    public Mono<DocumentCertification> document(UUID documentId, UUID institutionId) {
        return base.sql("SELECT * FROM certification_document WHERE id = :id AND institution_id = :i")
                .bind("id", documentId).bind("i", institutionId).map((row, meta) -> document(row)).one();
    }

    @Override
    public Mono<DocumentCertification> parCode(String code) {
        return base.sql("SELECT * FROM certification_document WHERE code = :code").bind("code", code)
                .map((row, meta) -> document(row)).one();
    }

    @Override
    public Mono<DocumentCertification> documentParId(UUID documentId) {
        return base.sql("SELECT * FROM certification_document WHERE id = :id").bind("id", documentId)
                .map((row, meta) -> document(row)).one();
    }

    @Override
    public Flux<DocumentCertification> documents(UUID institutionId, FiltreDocuments f, PageDemandee page) {
        return filtre(institutionId, f).avec("limite", page.taille()).avec("decalage", (long) page.decalage())
                .lier(base.sql("SELECT * FROM certification_document WHERE institution_id = :i" + conditions(f)
                        + " ORDER BY emis_le DESC, id LIMIT :limite OFFSET :decalage"))
                .map((row, meta) -> document(row)).all();
    }

    @Override
    public Mono<Long> compterDocuments(UUID institutionId, FiltreDocuments f) {
        return filtre(institutionId, f)
                .lier(base.sql("SELECT count(*) AS n FROM certification_document WHERE institution_id = :i"
                        + conditions(f)))
                .map((row, meta) -> row.get("n", Long.class)).one();
    }

    private static String conditions(FiltreDocuments f) {
        return (f.etat() == null ? "" : " AND etat = :e") + (f.type() == null ? "" : " AND type = :t")
                + (f.du() == null ? "" : " AND emis_le >= :du") + (f.au() == null ? "" : " AND emis_le < :au");
    }

    private static Parametres filtre(UUID institutionId, FiltreDocuments f) {
        Parametres p = Parametres.de().avec("i", institutionId);
        if (f.etat() != null) {
            p.avec("e", f.etat().name());
        }
        if (f.type() != null) {
            p.avec("t", f.type().name());
        }
        if (f.du() != null) {
            p.avec("du", f.du());
        }
        if (f.au() != null) {
            p.avec("au", f.au());
        }
        return p;
    }

    @Override
    public Flux<DocumentCertification> documentsDuTitulaire(String titulaireId, PageDemandee page) {
        return base.sql("SELECT * FROM certification_document WHERE titulaire_id = :ti "
                        + "ORDER BY emis_le DESC, id LIMIT :limite OFFSET :decalage")
                .bind("ti", titulaireId).bind("limite", page.taille()).bind("decalage", (long) page.decalage())
                .map((row, meta) -> document(row)).all();
    }

    @Override
    public Mono<Long> compterDocumentsDuTitulaire(String titulaireId) {
        return base.sql("SELECT count(*) AS n FROM certification_document WHERE titulaire_id = :ti")
                .bind("ti", titulaireId).map((row, meta) -> row.get("n", Long.class)).one();
    }

    private static DocumentCertification document(Row row) {
        return new DocumentCertification(row.get("id", UUID.class), row.get("code", String.class),
                TypeDocument.valueOf(row.get("type", String.class)), row.get("cours_id", UUID.class),
                row.get("numero", Integer.class), row.get("formation_titre", String.class),
                row.get("institution_id", UUID.class), row.get("titulaire_id", String.class),
                row.get("titulaire_nom", String.class), row.get("moyenne", BigDecimal.class),
                row.get("seuil", BigDecimal.class), EtatEmetteur.valueOf(row.get("etat_emetteur", String.class)),
                row.get("emis_le", Instant.class), row.get("emis_par", String.class),
                EtatDocument.valueOf(row.get("etat", String.class)), row.get("revoque_le", Instant.class),
                row.get("revoque_par", String.class), row.get("motif_revocation", String.class),
                row.get("empreinte", String.class), row.get("revision", Long.class), row.get("gabarit", Integer.class));
    }

    private static DocumentCertification avecRevision(DocumentCertification d, long revision) {
        return new DocumentCertification(d.id(), d.code(), d.type(), d.coursId(), d.numero(), d.formationTitre(),
                d.institutionId(), d.titulaireId(), d.titulaireNom(), d.moyenne(), d.seuil(), d.etatEmetteur(),
                d.emisLe(), d.emisPar(), d.etat(), d.revoqueLe(), d.revoquePar(), d.motifRevocation(), d.empreinte(),
                revision, d.gabarit());
    }
}
