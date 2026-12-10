package com.yowyob.teachingeducation.comptes.adapter.out.persistence;

import com.yowyob.teachingeducation.shared.isolation.PorteeGlobale;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

/** Ligne de la table {@code comptes_consentement}. */
@Table("comptes_consentement")
@PorteeGlobale(raison = "Consentement d'un compte public (CU02) : il appartient à l'utilisateur, "
        + "hors de toute institution ; chaque lecture filtre sur utilisateur_id.")
record ConsentementEntity(@Id UUID id, String utilisateurId, String document, String version, Instant accepteLe) {
}
