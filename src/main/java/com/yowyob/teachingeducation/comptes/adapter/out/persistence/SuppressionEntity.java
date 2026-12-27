package com.yowyob.teachingeducation.comptes.adapter.out.persistence;

import com.yowyob.teachingeducation.shared.isolation.PorteeGlobale;
import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

/** Ligne de la table {@code comptes_suppression}. */
@Table("comptes_suppression")
@PorteeGlobale(raison = "Suppression d'un compte public (CU02) : elle appartient à l'utilisateur, "
        + "hors de toute institution ; chaque lecture filtre sur utilisateur_id.")
record SuppressionEntity(@Id String utilisateurId, String etat, String motif, Instant demandeeLe,
        Instant effectueeLe, Instant transmiseKernelLe) {
}
