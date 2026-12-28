package com.yowyob.teachingeducation.institutions.adapter.out.persistence;

import static org.springframework.data.relational.core.query.Criteria.where;
import static org.springframework.data.relational.core.query.Query.query;

import com.yowyob.teachingeducation.institutions.application.port.out.InstitutionRepositoryPort;
import com.yowyob.teachingeducation.institutions.domain.EtatInstitution;
import com.yowyob.teachingeducation.institutions.domain.Institution;
import com.yowyob.teachingeducation.institutions.domain.TransitionInstitution;
import com.yowyob.teachingeducation.institutions.domain.TypeInstitution;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.data.r2dbc.core.R2dbcEntityTemplate;
import org.springframework.data.relational.core.query.Criteria;
import org.springframework.data.relational.core.query.Query;
import org.springframework.data.relational.core.query.Update;
import org.springframework.data.relational.core.sql.SqlIdentifier;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Implémentation R2DBC du dépôt des institutions et de leur historique.
 */
@Repository
class InstitutionRepositoryAdapter implements InstitutionRepositoryPort {

    private final R2dbcEntityTemplate template;

    InstitutionRepositoryAdapter(R2dbcEntityTemplate template) {
        this.template = template;
    }

    @Override
    public Mono<Institution> creer(Institution institution) {
        return template.insert(versEntite(institution))
                .flatMap(entite -> remplacerPieces(institution.id(), institution.piecesReferences())
                        .thenReturn(versDomaine(entite, institution.piecesReferences())));
    }

    @Override
    public Mono<Institution> mettreAJour(Institution institution) {
        return template.update(versEntite(institution))
                .flatMap(entite -> remplacerPieces(institution.id(), institution.piecesReferences())
                        .thenReturn(versDomaine(entite, institution.piecesReferences())));
    }

    @Override
    public Mono<Institution> mettreAJourSiEtat(
            Institution institution, EtatInstitution etatLu, Instant modifieeLeLue) {
        Map<SqlIdentifier, Object> valeurs = valeursMaj(institution);
        Criteria critere = where("id").is(institution.id())
                .and("etat").is(etatLu.name())
                .and("modifiee_le").is(modifieeLeLue);
        return template.update(InstitutionEntity.class)
                .matching(query(critere))
                .apply(Update.from(valeurs))
                .flatMap(nombre -> nombre == 0
                        ? Mono.error(new Erreurs.Conflit(
                                "ETAT_MODIFIE", "L'état de l'institution a changé. Rechargez puis réessayez."))
                        : remplacerPieces(institution.id(), institution.piecesReferences())
                                .thenReturn(institution));
    }

    @Override
    public Mono<Void> lierOrganisationKernelSiAbsente(UUID institutionId, String organisationKernelId) {
        return template.update(InstitutionEntity.class)
                .matching(query(where("id").is(institutionId).and("organisation_kernel_id").isNull()))
                .apply(Update.update("organisation_kernel_id", organisationKernelId))
                .then();
    }

    @Override
    public Mono<Void> marquerKycVerifie(UUID institutionId) {
        return template.update(InstitutionEntity.class)
                .matching(query(where("id").is(institutionId)))
                .apply(Update.update("kyc_verifie", true))
                .then();
    }

    @Override
    public Mono<Institution> trouver(UUID institutionId) {
        return template.selectOne(query(where("id").is(institutionId)), InstitutionEntity.class)
                .flatMap(this::chargerAvecPieces);
    }

    @Override
    public Mono<Boolean> existeParEmail(String emailInstitutionnel) {
        return template.exists(query(where("email_institutionnel").is(emailInstitutionnel)), InstitutionEntity.class);
    }

    @Override
    public Mono<Boolean> existeParCode(String code) {
        return template.exists(query(where("code").is(code)), InstitutionEntity.class);
    }

    @Override
    public Flux<Institution> fileEnAttente(PageDemandee page) {
        Criteria critere = where("etat").is(EtatInstitution.EN_ATTENTE.name())
                .and("dossier_complet").is(true);
        return template.select(InstitutionEntity.class)
                .matching(query(critere)
                        .sort(Sort.by(Sort.Order.asc("soumis_le"), Sort.Order.asc("id")))
                        .limit(page.taille())
                        .offset(page.decalage()))
                .all()
                .flatMapSequential(this::chargerAvecPieces);
    }

    @Override
    public Mono<Long> compterFileEnAttente() {
        Criteria critere = where("etat").is(EtatInstitution.EN_ATTENTE.name())
                .and("dossier_complet").is(true);
        return template.count(query(critere), InstitutionEntity.class);
    }

    @Override
    public Flux<Institution> sansOrganisationKernel() {
        return template.select(InstitutionEntity.class)
                .matching(query(where("organisation_kernel_id").isNull()
                        .or(where("organisation_kernel_id").is(""))))
                .all()
                .flatMapSequential(this::chargerAvecPieces);
    }

    @Override
    public Flux<Institution> pageParEtat(EtatInstitution etat, PageDemandee page) {
        Query requete = (etat == null ? Query.empty() : query(where("etat").is(etat.name())))
                .sort(Sort.by(Sort.Order.desc("cree_le"), Sort.Order.asc("id")))
                .limit(page.taille())
                .offset(page.decalage());
        return template.select(InstitutionEntity.class)
                .matching(requete)
                .all()
                .flatMapSequential(this::chargerAvecPieces);
    }

    @Override
    public Mono<Long> compterParEtat(EtatInstitution etat) {
        Query requete = etat == null ? Query.empty() : query(where("etat").is(etat.name()));
        return template.count(requete, InstitutionEntity.class);
    }

    @Override
    public Mono<Void> enregistrerTransition(TransitionInstitution transition) {
        HistoriqueDecisionEntity entite = new HistoriqueDecisionEntity(
                transition.id(),
                transition.institutionId(),
                transition.etatPrecedent() == null ? null : transition.etatPrecedent().name(),
                transition.nouvelEtat().name(),
                transition.action(),
                transition.motif(),
                transition.auteurId(),
                transition.creeLe());
        return template.insert(entite).then();
    }

    @Override
    public Flux<TransitionInstitution> historique(UUID institutionId) {
        return template.select(HistoriqueDecisionEntity.class)
                .matching(query(where("institution_id").is(institutionId))
                        .sort(Sort.by(Sort.Order.asc("cree_le"), Sort.Order.asc("id"))))
                .all()
                .map(e -> new TransitionInstitution(
                        e.id(),
                        e.institutionId(),
                        e.etatPrecedent() == null ? null : EtatInstitution.valueOf(e.etatPrecedent()),
                        EtatInstitution.valueOf(e.nouvelEtat()),
                        e.action(),
                        e.motif(),
                        e.auteurId(),
                        e.creeLe()));
    }

    private Mono<Institution> chargerAvecPieces(InstitutionEntity entite) {
        return template.select(PieceVerificationEntity.class)
                .matching(query(where("institution_id").is(entite.id()))
                        .sort(Sort.by(Sort.Order.asc("cree_le"), Sort.Order.asc("id"))))
                .all()
                .map(PieceVerificationEntity::referenceFichier)
                .collectList()
                .map(pieces -> versDomaine(entite, pieces));
    }

    private Mono<Void> remplacerPieces(UUID institutionId, List<String> pieces) {
        return template.delete(query(where("institution_id").is(institutionId)), PieceVerificationEntity.class)
                .thenMany(Flux.fromIterable(pieces)
                        .flatMap(ref -> template.insert(
                                new PieceVerificationEntity(UUID.randomUUID(), institutionId, ref, Instant.now()))))
                .then();
    }

    private static InstitutionEntity versEntite(Institution i) {
        return new InstitutionEntity(
                i.id(),
                i.nom(),
                i.pays(),
                i.code(),
                i.type().name(),
                i.representantLegal(),
                i.emailInstitutionnel(),
                i.etat().name(),
                i.dossierComplet(),
                i.pieceIdentiteRepresentantRef(),
                i.kycVerifie(),
                i.organisationKernelId(),
                i.motifDecision(),
                i.decisionPar(),
                i.revocationDemandeePar(),
                i.revocationMotif(),
                i.revocationDemandeeLe(),
                i.creePar(),
                i.creeLe(),
                i.soumisLe(),
                i.verifieeLe(),
                i.modifieeLe());
    }

    private static Map<SqlIdentifier, Object> valeursMaj(Institution i) {
        Map<SqlIdentifier, Object> valeurs = new HashMap<>();
        valeurs.put(SqlIdentifier.unquoted("nom"), i.nom());
        valeurs.put(SqlIdentifier.unquoted("pays"), i.pays());
        valeurs.put(SqlIdentifier.unquoted("code"), i.code());
        valeurs.put(SqlIdentifier.unquoted("type"), i.type().name());
        valeurs.put(SqlIdentifier.unquoted("representant_legal"), i.representantLegal());
        valeurs.put(SqlIdentifier.unquoted("email_institutionnel"), i.emailInstitutionnel());
        valeurs.put(SqlIdentifier.unquoted("etat"), i.etat().name());
        valeurs.put(SqlIdentifier.unquoted("dossier_complet"), i.dossierComplet());
        valeurs.put(SqlIdentifier.unquoted("piece_identite_representant_ref"), i.pieceIdentiteRepresentantRef());
        valeurs.put(SqlIdentifier.unquoted("kyc_verifie"), i.kycVerifie());
        valeurs.put(SqlIdentifier.unquoted("organisation_kernel_id"), i.organisationKernelId());
        valeurs.put(SqlIdentifier.unquoted("motif_decision"), i.motifDecision());
        valeurs.put(SqlIdentifier.unquoted("decision_par"), i.decisionPar());
        valeurs.put(SqlIdentifier.unquoted("revocation_demandee_par"), i.revocationDemandeePar());
        valeurs.put(SqlIdentifier.unquoted("revocation_motif"), i.revocationMotif());
        valeurs.put(SqlIdentifier.unquoted("revocation_demandee_le"), i.revocationDemandeeLe());
        valeurs.put(SqlIdentifier.unquoted("cree_par"), i.creePar());
        valeurs.put(SqlIdentifier.unquoted("cree_le"), i.creeLe());
        valeurs.put(SqlIdentifier.unquoted("soumis_le"), i.soumisLe());
        valeurs.put(SqlIdentifier.unquoted("verifiee_le"), i.verifieeLe());
        valeurs.put(SqlIdentifier.unquoted("modifiee_le"), i.modifieeLe());
        return valeurs;
    }

    private static Institution versDomaine(InstitutionEntity e, List<String> pieces) {
        return new Institution(
                e.id(),
                e.nom(),
                e.pays(),
                e.code(),
                TypeInstitution.valueOf(e.type()),
                e.representantLegal(),
                e.emailInstitutionnel(),
                EtatInstitution.valueOf(e.etat()),
                e.dossierComplet(),
                e.pieceIdentiteRepresentantRef(),
                pieces,
                e.kycVerifie(),
                e.organisationKernelId(),
                e.motifDecision(),
                e.decisionPar(),
                e.revocationDemandeePar(),
                e.revocationMotif(),
                e.revocationDemandeeLe(),
                e.creePar(),
                e.creeLe(),
                e.soumisLe(),
                e.verifieeLe(),
                e.modifieeLe());
    }
}
