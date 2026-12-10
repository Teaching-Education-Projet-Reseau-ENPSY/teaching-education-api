package com.yowyob.teachingeducation.acces.adapter.out.persistence;

import java.time.Instant;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

@Table("acces_droit")
record DroitAccesEntity(
        @Id UUID id,
        @Column("utilisateur_id") String utilisateurId,
        @Column("cible_type") String cibleType,
        @Column("cible_id") String cibleId,
        @Column("institution_id") String institutionId,
        @Column("origine") String origine,
        @Column("reference_origine") String referenceOrigine,
        @Column("etat") String etat,
        @Column("debut") Instant debut,
        @Column("fin") Instant fin,
        @Column("motif_revocation") String motifRevocation) {
}
