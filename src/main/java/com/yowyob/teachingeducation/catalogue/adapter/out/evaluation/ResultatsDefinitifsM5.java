package com.yowyob.teachingeducation.catalogue.adapter.out.evaluation;

import com.yowyob.teachingeducation.catalogue.application.port.out.ResultatsDefinitifsPort;
import com.yowyob.teachingeducation.catalogue.domain.ResultatPublie;
import com.yowyob.teachingeducation.evaluation.application.port.in.ConsulterResultatsPubliesUseCase;
import com.yowyob.teachingeducation.shared.web.Erreurs;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * Résultat définitif lu par le contrat M5/M6 ({@link ConsulterResultatsPubliesUseCase}). L'étudiant
 * est désigné par son identifiant utilisateur, celui que M8 utilise pour la progression.
 */
@Component
class ResultatsDefinitifsM5 implements ResultatsDefinitifsPort {

    private final ConsulterResultatsPubliesUseCase resultats;

    ResultatsDefinitifsM5(ConsulterResultatsPubliesUseCase resultats) {
        this.resultats = resultats;
    }

    @Override
    public Mono<ResultatPublie> definitif(UUID institutionId, String etudiantId, String programmeVersionId,
            String semestreId) {
        UUID programme = uuid(programmeVersionId);
        UUID semestre = uuid(semestreId);
        if (programme == null || semestre == null) {
            return Mono.empty();
        }
        return resultats.consulterPourCertification(institutionId, etudiantId, programme, semestre)
                .filter(r -> !r.nonEvalue() && r.moyenneSemestre() != null)
                .map(r -> new ResultatPublie(institutionId, etudiantId, programmeVersionId, semestreId,
                        r.moyenneSemestre(), r.creditsAcquis(), r.toutesUesValidees(),
                        r.detail() != null && r.detail().calculeLe() != null ? r.detail().calculeLe() : Instant.now()))
                .onErrorResume(Erreurs.RessourceIntrouvable.class, e -> Mono.empty())
                .onErrorResume(Erreurs.RegleMetier.class, e -> Mono.empty());
    }

    private static UUID uuid(String valeur) {
        try {
            return valeur == null ? null : UUID.fromString(valeur);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
