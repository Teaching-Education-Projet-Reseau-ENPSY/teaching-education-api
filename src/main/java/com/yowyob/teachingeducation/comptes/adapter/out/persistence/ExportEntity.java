package com.yowyob.teachingeducation.comptes.adapter.out.persistence;

import com.yowyob.teachingeducation.shared.isolation.PorteeGlobale;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

/** Ligne de la table {@code comptes_export}. */
@Table("comptes_export")
@PorteeGlobale(raison = "Export des données d'un compte public (CU02) : il appartient à l'utilisateur, "
        + "hors de toute institution ; chaque lecture filtre sur utilisateur_id.")
record ExportEntity(@Id UUID id, String utilisateurId, String etat, Instant demandeLe, Instant pretLe,
        Instant disponibleJusquAu, Long tailleOctets) {
}
