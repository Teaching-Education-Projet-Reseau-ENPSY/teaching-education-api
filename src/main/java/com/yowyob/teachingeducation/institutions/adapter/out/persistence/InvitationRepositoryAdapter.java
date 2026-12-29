package com.yowyob.teachingeducation.institutions.adapter.out.persistence;

import static org.springframework.data.relational.core.query.Criteria.where;
import static org.springframework.data.relational.core.query.Query.query;

import com.yowyob.teachingeducation.institutions.application.port.out.InvitationRepositoryPort;
import com.yowyob.teachingeducation.institutions.domain.EtatInvitation;
import com.yowyob.teachingeducation.institutions.domain.Invitation;
import com.yowyob.teachingeducation.shared.web.PageDemandee;
import com.yowyob.teachingeducation.shared.autorisation.domain.RoleCampus;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.r2dbc.core.R2dbcEntityTemplate;
import org.springframework.data.relational.core.query.Update;
import org.springframework.data.domain.Sort;
import org.springframework.data.relational.core.query.Criteria;
import org.springframework.data.relational.core.sql.SqlIdentifier;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Flux;

/** Implémentation R2DBC du dépôt des invitations. */
@Repository
class InvitationRepositoryAdapter implements InvitationRepositoryPort {

    private final R2dbcEntityTemplate template;

    InvitationRepositoryAdapter(R2dbcEntityTemplate template) {
        this.template = template;
    }

    @Override
    public Mono<Boolean> existeParEmail(UUID institutionId, String email) {
        return template.exists(query(where("institution_id").is(institutionId)
                        .and("email").is(email)
                        .and("etat").is(EtatInvitation.EN_ATTENTE.name())),
                InvitationEntity.class);
    }

    @Override
    public Mono<Invitation> creer(Invitation invitation) {
        return template.insert(versEntite(invitation)).map(this::versDomaine);
    }

    @Override
    public Mono<Invitation> trouver(UUID invitationId) {
        return template.selectOne(query(where("id").is(invitationId)), InvitationEntity.class)
                .map(this::versDomaine);
    }

    @Override
    public Mono<Invitation> trouverParEmpreinte(String empreinteJeton) {
        return template.selectOne(query(where("empreinte_jeton").is(empreinteJeton)), InvitationEntity.class)
                .map(this::versDomaine);
    }

    @Override
    public Flux<Invitation> page(UUID institutionId, EtatInvitation etat, PageDemandee page) {
        Criteria critere = where("institution_id").is(institutionId);
        if (etat != null) {
            critere = critere.and("etat").is(etat.name());
        }
        return template.select(InvitationEntity.class)
                .matching(query(critere)
                        .sort(Sort.by(Sort.Order.desc("cree_le"), Sort.Order.desc("id")))
                        .limit(page.taille())
                        .offset(page.decalage()))
                .all()
                .map(this::versDomaine);
    }

    @Override
    public Mono<Long> compter(UUID institutionId, EtatInvitation etat) {
        Criteria critere = where("institution_id").is(institutionId);
        if (etat != null) {
            critere = critere.and("etat").is(etat.name());
        }
        return template.count(query(critere), InvitationEntity.class);
    }

    @Override
    public Mono<Invitation> renvoyer(
            UUID invitationId, String nouvelleEmpreinte, Instant expireLe, Instant maintenant) {
        Map<SqlIdentifier, Object> valeurs = new HashMap<>();
        valeurs.put(SqlIdentifier.unquoted("etat"), EtatInvitation.EN_ATTENTE.name());
        valeurs.put(SqlIdentifier.unquoted("expire_le"), expireLe);
        valeurs.put(SqlIdentifier.unquoted("empreinte_jeton"), nouvelleEmpreinte);
        valeurs.put(SqlIdentifier.unquoted("modifiee_le"), maintenant);
        valeurs.put(SqlIdentifier.unquoted("acceptee_le"), null);
        valeurs.put(SqlIdentifier.unquoted("acceptee_par"), null);
        valeurs.put(SqlIdentifier.unquoted("envoi_le"), null);
        valeurs.put(SqlIdentifier.unquoted("kernel_delivery_id"), null);
        valeurs.put(SqlIdentifier.unquoted("echec_envoi_raison"), null);
        return template.update(InvitationEntity.class)
                .matching(query(where("id").is(invitationId)
                        .and("etat").in(EtatInvitation.EN_ATTENTE.name(), EtatInvitation.EXPIRE.name())))
                .apply(Update.from(valeurs))
                .flatMap(nombre -> nombre == 0
                        ? Mono.error(new Erreurs.Conflit(
                                "INVITATION_NON_RENVERSABLE",
                                "Cette invitation ne peut pas être renvoyée."))
                        : trouver(invitationId)
                                .switchIfEmpty(Mono.error(new Erreurs.RessourceIntrouvable(
                                        "Invitation introuvable."))));
    }

    @Override
    public Mono<Void> marquerEnvoiReussi(UUID invitationId, String kernelDeliveryId, Instant maintenant) {
        Map<SqlIdentifier, Object> valeurs = new HashMap<>();
        valeurs.put(SqlIdentifier.unquoted("envoi_le"), maintenant);
        valeurs.put(SqlIdentifier.unquoted("kernel_delivery_id"), kernelDeliveryId);
        valeurs.put(SqlIdentifier.unquoted("echec_envoi_raison"), null);
        valeurs.put(SqlIdentifier.unquoted("modifiee_le"), maintenant);
        return template.update(InvitationEntity.class)
                .matching(query(where("id").is(invitationId)))
                .apply(Update.from(valeurs))
                .then();
    }

    @Override
    public Mono<Void> marquerEnvoiEchoue(UUID invitationId, String raison, Instant maintenant) {
        Map<SqlIdentifier, Object> valeurs = new HashMap<>();
        valeurs.put(SqlIdentifier.unquoted("envoi_le"), maintenant);
        valeurs.put(SqlIdentifier.unquoted("kernel_delivery_id"), null);
        valeurs.put(SqlIdentifier.unquoted("echec_envoi_raison"), raison);
        valeurs.put(SqlIdentifier.unquoted("modifiee_le"), maintenant);
        return template.update(InvitationEntity.class)
                .matching(query(where("id").is(invitationId)))
                .apply(Update.from(valeurs))
                .then();
    }

    @Override
    public Mono<Boolean> accepterSiEnAttente(UUID invitationId, String utilisateurId, Instant maintenant) {
        Map<SqlIdentifier, Object> valeurs = new HashMap<>();
        valeurs.put(SqlIdentifier.unquoted("etat"), EtatInvitation.ACCEPTEE.name());
        valeurs.put(SqlIdentifier.unquoted("acceptee_le"), maintenant);
        valeurs.put(SqlIdentifier.unquoted("acceptee_par"), utilisateurId);
        valeurs.put(SqlIdentifier.unquoted("modifiee_le"), maintenant);
        return template.update(InvitationEntity.class)
                .matching(query(where("id").is(invitationId)
                        .and("etat").is(EtatInvitation.EN_ATTENTE.name())
                        .and("expire_le").greaterThan(maintenant)))
                .apply(Update.from(valeurs))
                .map(nombre -> nombre > 0);
    }

    @Override
    public Mono<Boolean> annulerSiEnAttente(UUID invitationId, Instant maintenant) {
        Map<SqlIdentifier, Object> valeurs = new HashMap<>();
        valeurs.put(SqlIdentifier.unquoted("etat"), EtatInvitation.ANNULEE.name());
        valeurs.put(SqlIdentifier.unquoted("modifiee_le"), maintenant);
        return template.update(InvitationEntity.class)
                .matching(query(where("id").is(invitationId)
                        .and("etat").is(EtatInvitation.EN_ATTENTE.name())))
                .apply(Update.from(valeurs))
                .map(nombre -> nombre > 0);
    }

    @Override
    public Mono<Void> expirerSiEnAttente(UUID invitationId, Instant maintenant) {
        Map<SqlIdentifier, Object> valeurs = new HashMap<>();
        valeurs.put(SqlIdentifier.unquoted("etat"), EtatInvitation.EXPIRE.name());
        valeurs.put(SqlIdentifier.unquoted("modifiee_le"), maintenant);
        return template.update(InvitationEntity.class)
                .matching(query(where("id").is(invitationId)
                        .and("etat").is(EtatInvitation.EN_ATTENTE.name())))
                .apply(Update.from(valeurs))
                .then();
    }

    private InvitationEntity versEntite(Invitation invitation) {
        return new InvitationEntity(
                invitation.id(),
                invitation.institutionId(),
                invitation.email(),
                invitation.role().name(),
                invitation.programmeVersionId(),
                invitation.etat().name(),
                invitation.expireLe(),
                invitation.empreinteJeton(),
                invitation.creeLe(),
                invitation.modifieeLe(),
                invitation.accepteeLe(),
                invitation.accepteePar(),
                invitation.envoiLe(),
                invitation.kernelDeliveryId(),
                invitation.echecEnvoiRaison());
    }

    private Invitation versDomaine(InvitationEntity entity) {
        return new Invitation(
                entity.id(),
                entity.institutionId(),
                entity.email(),
                RoleCampus.valueOf(entity.role()),
                entity.programmeVersionId(),
                EtatInvitation.valueOf(entity.etat()),
                entity.expireLe(),
                entity.empreinteJeton(),
                entity.creeLe(),
                entity.modifieeLe(),
                entity.accepteeLe(),
                entity.accepteePar(),
                entity.envoiLe(),
                entity.kernelDeliveryId(),
                entity.echecEnvoiRaison());
    }
}
