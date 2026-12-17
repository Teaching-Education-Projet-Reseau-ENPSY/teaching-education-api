package com.yowyob.teachingeducation.evaluation;

import com.yowyob.teachingeducation.shared.web.ContrainteUnicite;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class EvaluationConfiguration {

    @Bean
    ContrainteUnicite noteEtudiantUnique() {
        return new ContrainteUnicite("uk_eval_note_etudiant", "NOTE_DEJA_SAISIE",
                "Une note existe déjà pour cet étudiant sur cette évaluation.");
    }

    @Bean
    ContrainteUnicite bulletinActifUnique() {
        return new ContrainteUnicite("uk_eval_bulletin_actif", "BULLETIN_ACTIF_EXISTANT",
                "Un bulletin actif existe déjà pour cet étudiant sur ce semestre.");
    }

    @Bean
    ContrainteUnicite reglementVersionUnique() {
        return new ContrainteUnicite("uk_eval_reglement_version", "REGLEMENT_VERSION_EXISTANTE",
                "Cette version de règlement de notes existe déjà.");
    }

    @Bean
    ContrainteUnicite noteVersionUnique() {
        return new ContrainteUnicite("uk_eval_note_version", "NOTE_VERSION_EXISTANTE",
                "Cette version de note existe déjà.");
    }

    @Bean
    ContrainteUnicite bulletinVersionUnique() {
        return new ContrainteUnicite("uk_eval_bulletin_version", "BULLETIN_VERSION_EXISTANTE",
                "Cette version de bulletin existe déjà.");
    }

    @Bean
    ContrainteUnicite tentativeQuizNumeroUnique() {
        return new ContrainteUnicite("uk_eval_quiz_tentative_numero", "TENTATIVE_QUIZ_CONCURRENTE",
                "Une tentative de quiz simultanée a déjà été enregistrée.");
    }

    @Bean
    ContrainteUnicite depotTentativeUnique() {
        return new ContrainteUnicite("uk_eval_depot_tentative", "DEPOT_TENTATIVE_CONCURRENTE",
                "Un dépôt simultané a déjà été enregistré pour cette tentative.");
    }

    @Bean
    ContrainteUnicite depotCourantUnique() {
        return new ContrainteUnicite("uk_eval_depot_courant", "DEPOT_COURANT_CONCURRENT",
                "Un autre dépôt courant est déjà en cours d'enregistrement.");
    }
}
