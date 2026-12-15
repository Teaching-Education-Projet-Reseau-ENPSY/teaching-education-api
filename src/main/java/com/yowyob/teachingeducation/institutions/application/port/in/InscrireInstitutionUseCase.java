package com.yowyob.teachingeducation.institutions.application.port.in;

import com.yowyob.teachingeducation.institutions.domain.Institution;
import com.yowyob.teachingeducation.institutions.domain.TypeInstitution;
import java.util.List;
import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * Cas d'utilisation d'inscription et de suivi de dossier d'une institution (CU03).
 */
public interface InscrireInstitutionUseCase {

    Mono<Institution> inscrire(InscrireInstitutionCommande commande);

    Mono<Institution> completerDossier(CompleterDossierCommande commande);

    Mono<ConsultationInstitution> consulter(UUID institutionId);

    record InscrireInstitutionCommande(
            String nom,
            String pays,
            String code,
            TypeInstitution type,
            String representantLegal,
            String emailInstitutionnel,
            String pieceIdentiteRepresentantRef,
            List<String> piecesReferences,
            boolean soumettre) {
    }

    record CompleterDossierCommande(
            UUID institutionId,
            String pieceIdentiteRepresentantRef,
            List<String> piecesReferences,
            boolean soumettre) {
    }
}
