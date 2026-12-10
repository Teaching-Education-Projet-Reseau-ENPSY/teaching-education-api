package com.yowyob.teachingeducation.institutions.adapter.out.persistence;

import com.yowyob.teachingeducation.shared.isolation.PorteeGlobale;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

/**
 * Ligne de la table {@code institutions_institution}.
 */
@PorteeGlobale(raison = "Référentiel des institutions elles-mêmes et de leur cycle de vie plateforme (CU03-CU05).")
@Table("institutions_institution")
record InstitutionEntity(
        @Id UUID id,
        String nom,
        String pays,
        String code,
        String type,
        String representantLegal,
        String emailInstitutionnel,
        String etat,
        boolean dossierComplet,
        String pieceIdentiteRepresentantRef,
        boolean kycVerifie,
        String organisationKernelId,
        String motifDecision,
        String decisionPar,
        String revocationDemandeePar,
        String revocationMotif,
        Instant revocationDemandeeLe,
        String creePar,
        Instant creeLe,
        Instant soumisLe,
        Instant verifieeLe,
        Instant modifieeLe) {
}
