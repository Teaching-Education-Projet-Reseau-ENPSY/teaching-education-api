package com.yowyob.teachingeducation.evaluation.adapter.out.persistence;

import java.time.Instant;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

@Table("evaluation_depot")
record DepotEntity(
        @Id UUID id,
        UUID institutionId,
        UUID devoirId,
        String etudiantId,
        int numeroTentative,
        boolean estCourant,
        boolean estEnRetard,
        String accuseReception,
        String contenuTexte,
        String fichierId,
        String nomFichier,
        String typeFichier,
        Long tailleOctets,
        Instant deposeLe,
        String commentaireCorrection,
        String corrigePar,
        Instant corrigeLe) {
}
