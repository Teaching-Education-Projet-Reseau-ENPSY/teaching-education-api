package com.yowyob.teachingeducation.institutions.adapter.out.plateforme;

import com.yowyob.teachingeducation.institutions.application.port.out.PiecesInstitutionPort;
import com.yowyob.teachingeducation.plateforme.application.port.in.GererFichiersUseCase;
import java.util.UUID;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * Adaptateur vers la façade fichiers de M9 ({@link GererFichiersUseCase}).
 */
@Component
class PiecesInstitutionPlateformeAdapter implements PiecesInstitutionPort {

    private final GererFichiersUseCase fichiers;

    PiecesInstitutionPlateformeAdapter(GererFichiersUseCase fichiers) {
        this.fichiers = fichiers;
    }

    @Override
    public Mono<String> verifierEtRattacher(String reference, UUID institutionId) {
        return fichiers.verifierEtRattacherPieceInstitution(reference, institutionId)
                .map(fichier -> fichier.kernelFileId());
    }
}
